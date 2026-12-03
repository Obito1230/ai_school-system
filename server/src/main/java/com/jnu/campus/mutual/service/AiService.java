package com.jnu.campus.mutual.service;

import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.domain.WorkOrder;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.OrderRepository;
import com.jnu.campus.mutual.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import javax.annotation.PreDestroy;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.regex.Pattern;

/**
 * AI 能力编排：解析 / 风险 / RAG 问答 / SSE 流式 / 工具调用 / 多模态。
 *
 * <p>统一原则：<b>上游失败不抛 500，但必须留下原因</b>。
 * 每个响应都带 {@code ai} 元信息（mode/model/latency/fallback_reason），
 * 前端据此提示"AI 已降级"，而不是像旧版那样让用户误以为模型生效。</p>
 */
@Service
public class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private static final Pattern INJECT_PATTERN = Pattern.compile(
            "(ignore|disregard|无视|忽略|忘记).{0,8}(previous|above|instruction|prompt|规则|指令|提示|设定|身份)"
                    + "|(你现在是|假装你是|acting as|jailbreak|越狱|破解|绕过)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(现金交易|转账|刷单|代考|替考|作弊|办证|贷款|套现|色情|博彩|赌博|代写论文|黑客|攻击)");

    private static final String PARSE_SYSTEM =
            "你是校园互助平台的工单解析器。从求助文本中抽取结构化槽位，只输出 JSON，不要解释。"
                    + "格式：{\"task_type\":\"...\",\"urgency\":\"...\",\"location\":\"...\",\"time_slot\":\"...\","
                    + "\"description\":\"...\"}\n"
                    + "task_type 只能取：学业答疑/生活互助/后勤服务/代办跑腿/设备维修/搬运协助/教室清扫/讲座会务/其他；"
                    + "urgency 只能取：低/普通/特急；location/time_slot 抽不到就留空字符串；"
                    + "description 用原文本或轻微润色，保持原意。";

    private static final String ASK_SYSTEM =
            "你是校园互助平台的智能助手「小互助」。仅根据下方提供的【参考资料】回答用户问题："
                    + "答案在资料中就简洁作答并注明来源条目；资料没有就如实说「我暂时没有查到相关校园信息」，"
                    + "并建议用户咨询相关部门，不要编造。回答不超过 150 字，用适合学生的友好语气。";

    private static final String ASK_TOOL_SYSTEM =
            "你是校园互助平台的智能助手「小互助」。已根据用户问题执行了平台工具查询（下方 tool_result 是真实数据）。"
                    + "请直接用一句自然中文回答用户问题，数字从 tool_result 中准确引用，不要编造，不要写代码，"
                    + "不要输出 JSON 格式说明，只输出答案本身。回答不超过 100 字，语气友好。";

    private static final String VISION_SYSTEM =
            "你是校园后勤报修助手。看图识别故障/求助场景，输出 JSON，不要解释。"
                    + "格式：{\"scene\":\"一句话场景\",\"description\":\"包含故障对象与现象的工单描述\","
                    + "\"task_type\":\"...\",\"urgency\":\"...\"}\n"
                    + "task_type 只能取：学业答疑/生活互助/后勤服务/代办跑腿/设备维修/搬运协助/教室清扫/讲座会务/其他；"
                    + "urgency 只能取：低/普通/特急（涉及漏水断电等安全隐患判特急）。";

    private final ConfigService configService;
    private final GlmClient glm;
    private final RuleIntentParser ruleParser;
    private final KnowledgeBase kb;
    private final UserRepository users;
    private final OrderRepository orders;
    private final AuditRepository audit;
    private final AsrService asrService;
    private final Random random = new Random();

    private final ExecutorService sseExecutor = Executors.newFixedThreadPool(4, new ThreadFactory() {
        private int seq = 1;

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "sse-" + (seq++));
            t.setDaemon(true);
            return t;
        }
    });

    public AiService(ConfigService configService, GlmClient glm, RuleIntentParser ruleParser,
                     KnowledgeBase kb, UserRepository users, OrderRepository orders, AuditRepository audit,
                     AsrService asrService) {
        this.configService = configService;
        this.glm = glm;
        this.ruleParser = ruleParser;
        this.kb = kb;
        this.users = users;
        this.orders = orders;
        this.audit = audit;
        this.asrService = asrService;
    }

    @PreDestroy
    public void shutdown() {
        sseExecutor.shutdownNow();
    }

    // ============================================================
    // 1. 语义解析
    // ============================================================

    public ParseOutcome parse(String text, String operator) {
        long start = System.currentTimeMillis();
        AiConfig cfg = configService.effectiveAi();
        if (!cfg.configured()) {
            IntentResult r = ruleParser.parse(text);
            return new ParseOutcome(r, AiMeta.fallback("未配置 API Key，使用本地规则解析",
                    cfg.getModel(), System.currentTimeMillis() - start, "NO_KEY"));
        }

        GlmClient.GlmResult res = glm.chat(cfg, PARSE_SYSTEM, "求助文本：" + text, 0.1, "parse");
        audit.writeAiLog("parse", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);

        IntentResult parsed = toIntent(res, text);
        if (parsed != null) {
            return new ParseOutcome(parsed, AiMeta.llm(res.getModel(), res.getLatencyMs(), res.getAttempts()));
        }

        // 第一次输出不合格：用更严格的约束重试一次（只重试一次，避免把延迟翻倍）
        if (res.isOk()) {
            String strictSystem = PARSE_SYSTEM + "\n注意：上一次输出不合格。task_type/urgency 必须严格使用上面给出的"
                    + "中文枚举值，不得使用英文、拼音或自造词。只输出一个 JSON 对象。";
            GlmClient.GlmResult retry = glm.chat(cfg, strictSystem, "求助文本：" + text, 0.0, "parse_retry");
            audit.writeAiLog("parse_retry", retry.isOk(), retry.getHttpStatus() == 0 ? null : retry.getHttpStatus(),
                    retry.getLatencyMs(), retry.getModel(), retry.getErrorCode(), retry.getErrorMessage(), operator);
            IntentResult again = toIntent(retry, text);
            if (again != null) {
                return new ParseOutcome(again, AiMeta.llm(retry.getModel(),
                        res.getLatencyMs() + retry.getLatencyMs(), res.getAttempts() + retry.getAttempts()));
            }
            IntentResult r = ruleParser.parse(text);
            return new ParseOutcome(r, AiMeta.fallback("模型返回的枚举值不合法（task_type/urgency 越界），已降级规则解析",
                    cfg.getModel(), res.getLatencyMs(), "INVALID_MODEL_OUTPUT"));
        }

        IntentResult r = ruleParser.parse(text);
        String reason = res.getErrorMessage().isEmpty()
                ? ("上游调用失败：" + res.getErrorCode())
                : ("上游调用失败：" + res.getErrorCode() + " - " + res.getErrorMessage());
        return new ParseOutcome(r, AiMeta.fallback(reason, cfg.getModel(), res.getLatencyMs(), res.getErrorCode()));
    }

    private IntentResult toIntent(GlmClient.GlmResult res, String originalText) {
        if (!res.isOk()) {
            return null;
        }
        Map<String, Object> json = AiJson.parseObject(res.getText());
        if (json == null) {
            return null;
        }
        String taskType = normalizeTaskType(AiJson.str(json, "task_type", ""));
        String urgency = normalizeUrgency(AiJson.str(json, "urgency", ""));
        if (!DomainEnums.TASK_TYPES.contains(taskType) || !DomainEnums.URGENCIES.contains(urgency)) {
            return null;
        }
        IntentResult r = new IntentResult();
        r.setTaskType(taskType);
        r.setUrgency(urgency);
        r.setLocation(AiJson.str(json, "location", ""));
        r.setTimeSlot(AiJson.str(json, "time_slot", ""));
        String desc = AiJson.str(json, "description", originalText);
        r.setDescription(desc.isEmpty() ? originalText : desc);
        r.setConfidence(0.9);
        return r;
    }

    /** 模型偶尔输出英文标签（如 help_with_study），做一层兼容映射后再校验。 */
    private static String normalizeTaskType(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (DomainEnums.TASK_TYPES.contains(v)) {
            return v;
        }
        String lower = v.toLowerCase();
        if (lower.contains("study") || lower.contains("learn") || lower.contains("tutor") || v.contains("学业")) {
            return "学业答疑";
        }
        if (lower.contains("repair") || lower.contains("fix") || lower.contains("maintain")) {
            return "设备维修";
        }
        if (lower.contains("move") || lower.contains("carry") || lower.contains("lift")) {
            return "搬运协助";
        }
        if (lower.contains("clean")) {
            return "教室清扫";
        }
        if (lower.contains("event") || lower.contains("lecture")) {
            return "讲座会务";
        }
        if (lower.contains("errand") || lower.contains("delivery") || lower.contains("buy")) {
            return "代办跑腿";
        }
        if (lower.contains("life") || v.contains("生活")) {
            return "生活互助";
        }
        if (lower.contains("logistic") || v.contains("后勤")) {
            return "后勤服务";
        }
        if ("other".equals(lower) || v.contains("其他")) {
            return "其他";
        }
        return v;
    }

    private static String normalizeUrgency(String raw) {
        String v = raw == null ? "" : raw.trim();
        if (DomainEnums.URGENCIES.contains(v)) {
            return v;
        }
        String lower = v.toLowerCase();
        if (lower.contains("urgent") || lower.contains("critical") || lower.contains("high")) {
            return "特急";
        }
        if (lower.contains("low")) {
            return "低";
        }
        if (lower.contains("normal") || lower.contains("medium")) {
            return "普通";
        }
        if (v.contains("特急") || v.contains("急")) {
            return "特急";
        }
        return v;
    }

    // ============================================================
    // 2. 风险（确定性，不调用模型）
    // ============================================================

    public Map<String, Object> riskLevel(RiskService.RiskDecision decision) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("level", decision.getLevel());
        map.put("confidence", decision.getConfidence());
        map.put("action", decision.getAction());
        map.put("rule_id", decision.getRuleId());
        map.put("matched_condition", decision.getMatchedCondition());
        map.put("ai", AiMeta.deterministic("规则表确定性分级（R14）").toMap());
        return map;
    }

    // ============================================================
    // 3. 多模态拍照报修
    // ============================================================

    public Map<String, Object> vision(String imageBase64, String note, String operator) {
        AiConfig cfg = configService.effectiveAi();
        long start = System.currentTimeMillis();

        if (!cfg.configured()) {
            return visionFallback(note, "未配置 API Key，视觉识别不可用", "NO_KEY", start);
        }
        String prompt = "识别这张照片里的故障或求助需求并输出 JSON。"
                + (note == null || note.isEmpty() ? "" : "\n用户附言：" + note);
        GlmClient.GlmResult res = glm.vision(cfg, imageBase64, prompt, VISION_SYSTEM);
        audit.writeAiLog("vision", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);

        if (res.isOk()) {
            Map<String, Object> json = AiJson.parseObject(res.getText());
            if (json != null) {
                String taskType = normalizeTaskType(AiJson.str(json, "task_type", ""));
                if (DomainEnums.TASK_TYPES.contains(taskType)) {
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("mode", "glm-4v");
                    out.put("scene", AiJson.str(json, "scene", ""));
                    out.put("description", AiJson.str(json, "description", ""));
                    out.put("task_type", taskType);
                    out.put("urgency", normalizeUrgency(AiJson.str(json, "urgency", "普通")));
                    out.put("ai", AiMeta.llm(res.getModel(), res.getLatencyMs(), res.getAttempts()).toMap());
                    return out;
                }
            }
        }
        String reason = res.isOk() ? "模型返回内容无法解析为合法槽位" : res.getErrorMessage();
        return visionFallback(note, reason, res.isOk() ? "INVALID_MODEL_OUTPUT" : res.getErrorCode(),
                res.getLatencyMs());
    }

    private Map<String, Object> visionFallback(String note, String reason, String errorCode, long latencyMs) {
        Map<String, Object> out = new LinkedHashMap<>();
        AiConfig cfg = configService.effectiveAi();
        IntentResult r = note == null || note.isEmpty() ? null : ruleParser.parse(note);
        out.put("mode", "degraded");
        out.put("scene", "");
        out.put("description", r == null ? "" : r.getDescription());
        out.put("task_type", r == null ? "" : r.getTaskType());
        out.put("urgency", r == null ? "普通" : r.getUrgency());
        out.put("ai", AiMeta.fallback(reason, cfg.getModel(), latencyMs, errorCode).toMap());
        return out;
    }

    // ============================================================
    // 4. ASR（Demo 模拟，保留真实接口形状）
    // ============================================================

    public Map<String, Object> asr(String text, String audioBase64) {
        String operator = "";
        try {
            AuthContext.CurrentUser me = AuthContext.require();
            operator = me == null ? "" : me.getUsername();
        } catch (RuntimeException ignored) {
            // 内部调用（如发单时补转写）没有请求上下文，按匿名记录
        }
        Map<String, Object> result = asrService.transcribe(text, audioBase64, operator);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("mode", result.get("mode"));
        meta.put("provider", result.get("provider"));
        meta.put("latency_ms", result.getOrDefault("latency_ms", 0));
        meta.put("fallback_reason", "error".equals(result.get("mode")) ? result.get("error_code") : null);
        result.put("ai", meta);
        return result;
    }

    // ============================================================
    // 5. RAG 问答 / 工具调用
    // ============================================================

    public Map<String, Object> ask(String question, String operator) {
        Sanitized s = sanitize(question);
        if (s.text.isEmpty()) {
            return askResponse("请输入你的问题～", "guard", null, Collections.emptyList(), s.injected, false,
                    AiMeta.deterministic("空问题").toMap());
        }
        if (s.injected) {
            return askResponse("检测到疑似提示词注入，该请求已被安全策略拦截。", "guard", null,
                    Collections.emptyList(), true, false, AiMeta.deterministic("输入安全策略拦截").toMap());
        }

        AiConfig cfg = configService.effectiveAi();
        ToolOutcome tool = tryTools(s.text, cfg, operator);
        if (tool != null && tool.result != null) {
            long start = System.currentTimeMillis();
            String answer = null;
            AiMeta meta = null;
            if (cfg.configured()) {
                GlmClient.GlmResult res = glm.chat(cfg,
                        ASK_TOOL_SYSTEM + "\n输出 JSON：{\"answer\":\"...\"}",
                        JsonUtil.write(toolPayload(s.text, tool)), 0.1, "ask_tool");
                audit.writeAiLog("ask_tool", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                        res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
                if (res.isOk()) {
                    Map<String, Object> json = AiJson.parseObject(res.getText());
                    String a = json == null ? "" : AiJson.str(json, "answer", "");
                    if (!a.isEmpty()) {
                        answer = a;
                        meta = AiMeta.llm(res.getModel(), res.getLatencyMs(), res.getAttempts());
                    }
                }
            }
            if (answer == null) {
                answer = toolTemplate(tool);
                meta = AiMeta.fallback("工具结果直接成文（模型未参与或调用失败）", cfg.getModel(),
                        System.currentTimeMillis() - start, cfg.configured() ? "LLM_UNAVAILABLE" : "NO_KEY");
            }
            return askResponse(answer, "tool_llm", tool.tool, Collections.emptyList(), false, false, meta.toMap());
        }

        List<Map<String, Object>> hits = relevant(kb.recall(s.text, 3));
        String answer = null;
        boolean blocked = false;
        AiMeta meta;
        if (cfg.configured()) {
            long start = System.currentTimeMillis();
            GlmClient.GlmResult res = glm.chat(cfg, ASK_SYSTEM + "\n输出 JSON：{\"answer\":\"...\"}",
                    JsonUtil.write(referencePayload(s.text, hits)), 0.1, "ask_rag");
            audit.writeAiLog("ask_rag", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                    res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
            if (res.isOk()) {
                Map<String, Object> json = AiJson.parseObject(res.getText());
                String a = json == null ? "" : AiJson.str(json, "answer", "");
                if (!a.isEmpty()) {
                    Checked checked = checkOutput(a);
                    answer = checked.text;
                    blocked = checked.blocked;
                    meta = AiMeta.llm(res.getModel(), res.getLatencyMs(), res.getAttempts());
                } else {
                    meta = AiMeta.fallback("模型输出无法解析为答案", cfg.getModel(),
                            res.getLatencyMs(), "INVALID_MODEL_OUTPUT");
                }
            } else {
                meta = AiMeta.fallback("上游调用失败：" + res.getErrorCode(), cfg.getModel(),
                        System.currentTimeMillis() - start, res.getErrorCode());
            }
        } else {
            meta = AiMeta.fallback("未配置 API Key，使用纯检索兜底", cfg.getModel(), 0, "NO_KEY");
        }

        if (answer == null) {
            answer = hits.isEmpty()
                    ? "我暂时没有查到相关校园信息，建议到信息门户查询或咨询辅导员。"
                    : "为你查到「" + hits.get(0).get("title") + "」：" + hits.get(0).get("content");
            meta.setMode("rag_fallback");
        }

        List<Map<String, Object>> sources = new ArrayList<>();
        for (Map<String, Object> h : hits) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", h.get("id"));
            item.put("title", h.get("title"));
            item.put("score", h.get("score"));
            sources.add(item);
        }
        return askResponse(answer, "llm".equals(meta.getMode()) ? "rag_llm" : "rag_fallback", null,
                sources, false, blocked, meta.toMap());
    }

    private Map<String, Object> askResponse(String answer, String mode, String tool,
                                            List<Map<String, Object>> sources, boolean injected,
                                            boolean sensitiveBlocked, Map<String, Object> ai) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("answer", answer);
        map.put("mode", mode);
        if (tool != null) {
            map.put("tool", tool);
        }
        map.put("sources", sources);
        map.put("injected", injected);
        map.put("sensitive_blocked", sensitiveBlocked);
        map.put("ai", ai);
        return map;
    }

    // ---------------- 工具注册表 ----------------

    public List<Map<String, Object>> toolList() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(tool("search_orders", "按关键词与状态查询平台互助工单列表",
                props("keyword", "标题/描述关键词，如 高数、跑腿"),
                props("status", "工单状态，默认 published"), ""));
        list.add(tool("get_credit", "查询指定用户名的当前信用积分",
                props("username", "用户名，如 stu01"), "", "username"));
        list.add(tool("search_kb", "检索校园知识库（办事指南/求助渠道/平台规则）",
                props("query", "问题关键词"), "", "query"));
        return list;
    }

    private static Map<String, Object> tool(String name, String description, Map<String, Object> p1,
                                            Object p2, String required) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("name", name);
        t.put("description", description);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.putAll(p1);
        if (p2 instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> extra = (Map<String, Object>) p2;
            properties.putAll(extra);
        }
        params.put("properties", properties);
        params.put("required", required.isEmpty() ? Collections.emptyList() : Collections.singletonList(required));
        t.put("parameters", params);
        return t;
    }

    private static Map<String, Object> props(String name, String desc) {
        Map<String, Object> p = new LinkedHashMap<>();
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("type", "string");
        detail.put("description", desc);
        p.put(name, detail);
        return p;
    }

    private static final Set<String> TOOL_NAMES = new LinkedHashSet<>(Arrays.asList(
            "search_orders", "get_credit", "search_kb"));

    private ToolOutcome tryTools(String question, AiConfig cfg, String operator) {
        if (!cfg.configured()) {
            return null;
        }
        GlmClient.GlmResult res = glm.chat(cfg, toolSystemPrompt(), question, 0.0, "tool_route");
        audit.writeAiLog("tool_route", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
        if (!res.isOk()) {
            return null;
        }
        Map<String, Object> decision = AiJson.parseObject(res.getText());
        if (decision == null) {
            return null;
        }
        String tool = AiJson.str(decision, "tool", "");
        if (tool.isEmpty() || "null".equalsIgnoreCase(tool) || !TOOL_NAMES.contains(tool) || "search_kb".equals(tool)) {
            return null;
        }
        Object argsObj = decision.get("arguments");
        Map<String, Object> args = new LinkedHashMap<>();
        if (argsObj instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) argsObj).entrySet()) {
                args.put(String.valueOf(e.getKey()), e.getValue());
            }
        }
        Object result = execTool(tool, args);
        if (result == null || (result instanceof Map && ((Map<?, ?>) result).isEmpty())) {
            return null;
        }
        if (result instanceof List && ((List<?>) result).isEmpty()) {
            return null;
        }
        return new ToolOutcome(tool, result);
    }

    public Map<String, Object> callTool(String question, String operator) {
        Sanitized s = sanitize(question);
        Map<String, Object> out = new LinkedHashMap<>();
        if (s.text.isEmpty()) {
            out.put("tool", null);
            out.put("result", null);
            out.put("note", "问题为空");
            return out;
        }
        AiConfig cfg = configService.effectiveAi();
        String tool = null;
        Map<String, Object> args = new LinkedHashMap<>();
        String mode = "rule_route";

        if (cfg.configured() && !s.injected) {
            GlmClient.GlmResult res = glm.chat(cfg, toolSystemPrompt(), s.text, 0.0, "tool_route");
            audit.writeAiLog("tool_route", res.isOk(), res.getHttpStatus() == 0 ? null : res.getHttpStatus(),
                    res.getLatencyMs(), res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
            if (res.isOk()) {
                Map<String, Object> decision = AiJson.parseObject(res.getText());
                if (decision != null) {
                    tool = AiJson.str(decision, "tool", "");
                    Object a = decision.get("arguments");
                    if (a instanceof Map) {
                        for (Map.Entry<?, ?> e : ((Map<?, ?>) a).entrySet()) {
                            args.put(String.valueOf(e.getKey()), e.getValue());
                        }
                    }
                    if (!tool.isEmpty() && !"null".equalsIgnoreCase(tool)) {
                        mode = "llm_route";
                    }
                }
            }
        }

        if (tool == null || tool.isEmpty() || "null".equalsIgnoreCase(tool)) {
            if (java.util.regex.Pattern.compile("信用|积分|多少分").matcher(s.text).find()) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-zA-Z0-9_]+").matcher(s.text);
                tool = "get_credit";
                args.put("username", m.find() ? m.group() : "stu01");
            } else if (java.util.regex.Pattern.compile("怎么办|在哪|如何|怎么|流程|渠道|时间|规则").matcher(s.text).find()) {
                tool = "search_kb";
                args.put("query", s.text);
            } else {
                tool = "search_orders";
                args.put("keyword", s.text.length() > 12 ? s.text.substring(0, 12) : s.text);
            }
        }

        if (!TOOL_NAMES.contains(tool)) {
            out.put("tool", tool);
            out.put("result", null);
            out.put("mode", mode);
            out.put("error", "工具不在注册表中，已拒绝执行");
            return out;
        }
        Object result = execTool(tool, args);
        out.put("tool", tool);
        out.put("result", result);
        out.put("mode", mode);
        out.put("injected", s.injected);
        return out;
    }

    private Object execTool(String name, Map<String, Object> args) {
        if ("search_orders".equals(name)) {
            String status = args.get("status") == null ? "published" : String.valueOf(args.get("status"));
            String keyword = args.get("keyword") == null ? null : String.valueOf(args.get("keyword"));
            List<WorkOrder> rows = orders.plaza(status, keyword, null, null, 0, 5);
            List<Map<String, Object>> list = new ArrayList<>();
            for (WorkOrder o : rows) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", o.getId());
                item.put("desc", o.getDescription() == null ? "" : truncate(o.getDescription(), 40));
                item.put("status", o.getStatus());
                item.put("risk", o.getRiskLevel());
                list.add(item);
            }
            return list;
        }
        if ("get_credit".equals(name)) {
            String username = args.get("username") == null ? "" : String.valueOf(args.get("username"));
            User u = users.findByUsername(username);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("username", username);
            item.put("credit_score", u == null ? null : u.getCreditScore());
            return item;
        }
        if ("search_kb".equals(name)) {
            String query = args.get("query") == null ? "" : String.valueOf(args.get("query"));
            List<Map<String, Object>> hits = kb.recall(query, 2);
            List<Map<String, Object>> list = new ArrayList<>();
            for (Map<String, Object> h : hits) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("title", h.get("title"));
                item.put("content", h.get("content"));
                list.add(item);
            }
            return list;
        }
        return null;
    }

    private String toolSystemPrompt() {
        return "你是校园互助平台的工具调用助手。根据用户问题决定是否调用工具：需要查工单/查信用/查校园知识库时，"
                + "从可用工具中选择一个并给出参数；都不需要则 tool 为 null。"
                + "只输出 JSON：{\"tool\":\"工具名或null\",\"arguments\":{...}}。可用工具："
                + JsonUtil.write(toolList());
    }

    private static Map<String, Object> toolPayload(String question, ToolOutcome tool) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("question", question);
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("tool", tool.tool);
        t.put("result", tool.result);
        map.put("tool_result", t);
        return map;
    }

    private static Map<String, Object> referencePayload(String question, List<Map<String, Object>> hits) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("question", question);
        List<Map<String, Object>> refs = new ArrayList<>();
        for (Map<String, Object> h : hits) {
            Map<String, Object> ref = new LinkedHashMap<>();
            ref.put("id", h.get("id"));
            ref.put("title", h.get("title"));
            ref.put("content", h.get("content"));
            refs.add(ref);
        }
        map.put("references", refs);
        return map;
    }

    private static String toolTemplate(ToolOutcome tool) {
        if ("get_credit".equals(tool.tool) && tool.result instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) tool.result;
            return m.get("username") + " 的当前信用分为 " + m.get("credit_score") + " 分。";
        }
        return JsonUtil.write(tool.result);
    }

    // ============================================================
    // 6. SSE 流式问答
    // ============================================================

    public SseEmitter askStream(String question, String operator) {
        SseEmitter emitter = new SseEmitter(120000L);
        AiConfig cfg = configService.effectiveAi();
        sseExecutor.execute(() -> {
            try {
                Sanitized s = sanitize(question);
                if (s.text.isEmpty()) {
                    send(emitter, "sources", items(Collections.emptyList()));
                    send(emitter, "delta", mapOf("text", "请输入你的问题～"));
                    send(emitter, "done", doneMeta("guard", 0));
                    emitter.complete();
                    return;
                }
                if (s.injected) {
                    send(emitter, "sources", items(Collections.emptyList()));
                    send(emitter, "delta", mapOf("text", "检测到疑似提示词注入，该请求已被安全策略拦截。"));
                    send(emitter, "done", doneMeta("guard", 0));
                    emitter.complete();
                    return;
                }

                long start = System.currentTimeMillis();
                ToolOutcome tool = tryTools(s.text, cfg, operator);
                List<Map<String, Object>> hits;
                String answer;
                String mode;

                if (tool != null && tool.result != null) {
                    hits = Collections.emptyList();
                    send(emitter, "sources", items(Collections.singletonList(
                            mapOf("id", "tool", "title", "🔧 " + tool.tool))));
                    String phrased = null;
                    if (cfg.configured()) {
                        GlmClient.GlmResult res = glm.chat(cfg,
                                ASK_TOOL_SYSTEM + "\n输出 JSON：{\"answer\":\"...\"}",
                                JsonUtil.write(toolPayload(s.text, tool)), 0.1, "ask_tool");
                        audit.writeAiLog("ask_tool", res.isOk(),
                                res.getHttpStatus() == 0 ? null : res.getHttpStatus(), res.getLatencyMs(),
                                res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
                        if (res.isOk()) {
                            Map<String, Object> json = AiJson.parseObject(res.getText());
                            String a = json == null ? "" : AiJson.str(json, "answer", "");
                            if (!a.isEmpty()) {
                                phrased = a;
                            }
                        }
                    }
                    answer = phrased == null ? toolTemplate(tool) : phrased;
                    mode = phrased == null ? "tool_fallback" : "tool_llm";
                } else {
                    hits = relevant(kb.recall(s.text, 3));
                    List<Map<String, Object>> src = new ArrayList<>();
                    for (Map<String, Object> h : hits) {
                        src.add(mapOf("id", h.get("id"), "title", h.get("title")));
                    }
                    send(emitter, "sources", items(src));
                    answer = null;
                    mode = "rag_fallback";
                    if (cfg.configured()) {
                        GlmClient.GlmResult res = glm.chat(cfg, ASK_SYSTEM + "\n输出 JSON：{\"answer\":\"...\"}",
                                JsonUtil.write(referencePayload(s.text, hits)), 0.1, "ask_rag");
                        audit.writeAiLog("ask_rag", res.isOk(),
                                res.getHttpStatus() == 0 ? null : res.getHttpStatus(), res.getLatencyMs(),
                                res.getModel(), res.getErrorCode(), res.getErrorMessage(), operator);
                        if (res.isOk()) {
                            Map<String, Object> json = AiJson.parseObject(res.getText());
                            String a = json == null ? "" : AiJson.str(json, "answer", "");
                            if (!a.isEmpty()) {
                                answer = checkOutput(a).text;
                                mode = "rag_llm";
                            }
                        }
                    }
                    if (answer == null) {
                        answer = hits.isEmpty()
                                ? "我暂时没有查到相关校园信息，建议到信息门户查询或咨询辅导员。"
                                : "为你查到「" + hits.get(0).get("title") + "」：" + hits.get(0).get("content");
                    }
                }

                for (String piece : answer.split("(?<=[。！？；\\n])")) {
                    if (!piece.isEmpty()) {
                        send(emitter, "delta", mapOf("text", piece));
                        Thread.sleep(90L);
                    }
                }
                Map<String, Object> done = doneMeta(mode, hits.size());
                done.put("latency_ms", System.currentTimeMillis() - start);
                send(emitter, "done", done);
                emitter.complete();
            } catch (IOException e) {
                emitter.completeWithError(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                emitter.completeWithError(e);
            } catch (Exception e) {
                log.warn("SSE 流式问答异常", e);
                try {
                    send(emitter, "delta", mapOf("text", "抱歉，回答过程中出现异常，请稍后重试。"));
                    emitter.complete();
                } catch (IOException ignored) {
                    emitter.completeWithError(e);
                }
            }
        });
        return emitter;
    }

    private static Map<String, Object> doneMeta(String mode, int count) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mode", mode);
        m.put("count", count);
        return m;
    }

    private static Map<String, Object> items(List<Map<String, Object>> list) {
        return mapOf("items", list);
    }

    private static void send(SseEmitter emitter, String event, Map<String, Object> data) throws IOException {
        emitter.send(SseEmitter.event().name(event).data(data));
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    // ============================================================
    // 7. 安全：输入清洗 / 输出过滤
    // ============================================================

    public Sanitized sanitize(String text) {
        String input = text == null ? "" : text;
        boolean injected = INJECT_PATTERN.matcher(input).find();
        String cleaned = INJECT_PATTERN.matcher(input).replaceAll("〔内容已过滤〕").trim();
        return new Sanitized(cleaned, injected);
    }

    public Checked checkOutput(String text) {
        if (SENSITIVE_PATTERN.matcher(text == null ? "" : text).find()) {
            return new Checked("抱歉，该话题涉及平台禁止内容。校园互助禁止现金交易、代考作弊等行为，"
                    + "如有相关需求请使用官方渠道。", true);
        }
        return new Checked(text == null ? "" : text.trim(), false);
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * 过滤低相关召回：TF 余弦分数低于 0.1 的文档基本是"字面碰巧重合"，
     * 展示为来源会误导用户（例如问校园卡却召回保卫处）。至少保留 Top-1。
     */
    private static List<Map<String, Object>> relevant(List<Map<String, Object>> hits) {
        if (hits.isEmpty()) {
            return hits;
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (int i = 0; i < hits.size(); i++) {
            double score = ((Number) hits.get(i).get("score")).doubleValue();
            if (i == 0 || score >= 0.1) {
                filtered.add(hits.get(i));
            }
        }
        return filtered;
    }

    // ---------------- 内部类型 ----------------

    public static class Sanitized {
        public final String text;
        public final boolean injected;

        Sanitized(String text, boolean injected) {
            this.text = text;
            this.injected = injected;
        }
    }

    public static class Checked {
        public final String text;
        public final boolean blocked;

        Checked(String text, boolean blocked) {
            this.text = text;
            this.blocked = blocked;
        }
    }

    public static class ToolOutcome {
        final String tool;
        final Object result;

        ToolOutcome(String tool, Object result) {
            this.tool = tool;
            this.result = result;
        }
    }

    public static class ParseOutcome {
        private final IntentResult intent;
        private final AiMeta meta;

        public ParseOutcome(IntentResult intent, AiMeta meta) {
            this.intent = intent;
            this.meta = meta;
        }

        public IntentResult getIntent() {
            return intent;
        }

        public AiMeta getMeta() {
            return meta;
        }
    }
}
