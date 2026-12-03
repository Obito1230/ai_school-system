package com.jnu.campus.mutual.service;

import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.config.AppProperties;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.ConfigRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 接入配置中心。
 *
 * <p>解决旧版的三个痛点：</p>
 * <ul>
 *   <li>配置只能改 .env 后重启，测试时容易读到旧进程的旧配置；</li>
 *   <li>没有"真实调用一次"的检测，key_len>0 被误判为配置成功；</li>
 *   <li>调用失败没有原因，全部退化成规则解析且前端无感知。</li>
 * </ul>
 *
 * <p>现在：配置存 app_configs（DB 优先于环境变量），保存即时生效；
 * 提供真实连通性测试与可执行的诊断建议；每次调用写 ai_call_logs。</p>
 */
@Service
public class ConfigService {

    private static final String K_API_KEY = "ai.apiKey";
    private static final String K_BASE_URL = "ai.baseUrl";
    private static final String K_MODEL = "ai.model";
    private static final String K_VL_MODEL = "ai.vlModel";
    private static final String K_TIMEOUT = "ai.timeout";
    private static final String K_PROXY = "ai.proxy";
    private static final String K_RETRIES = "ai.maxRetries";
    private static final String K_LAST_TEST = "ai.lastTest";
    private static final String K_LAST_TEST_AT = "ai.lastTestAt";

    private static final String K_ASR_PROVIDER = "asr.provider";
    private static final String K_ASR_KEY = "asr.apiKey";
    private static final String K_ASR_BASE = "asr.baseUrl";
    private static final String K_ASR_MODEL = "asr.model";
    private static final String K_ASR_TIMEOUT = "asr.timeout";

    private final ConfigRepository configs;
    private final AuditRepository audit;
    private final GlmClient glm;
    private final AppProperties props;

    public ConfigService(ConfigRepository configs, AuditRepository audit, GlmClient glm, AppProperties props) {
        this.configs = configs;
        this.audit = audit;
        this.glm = glm;
        this.props = props;
    }

    /** 生效配置：数据库 > 环境变量/.env > 默认值。 */
    public AiConfig effectiveAi() {
        AiConfig cfg = new AiConfig();
        cfg.setApiKey(pick(K_API_KEY, props.getAi().getApiKey()));
        cfg.setBaseUrl(pick(K_BASE_URL, props.getAi().getBaseUrl()));
        cfg.setModel(pick(K_MODEL, props.getAi().getModel()));
        cfg.setVlModel(pick(K_VL_MODEL, props.getAi().getVlModel()));
        cfg.setTimeoutSeconds(intPick(K_TIMEOUT, props.getAi().getTimeoutSeconds()));
        cfg.setProxy(pick(K_PROXY, props.getAi().getProxy()));
        cfg.setMaxRetries(intPick(K_RETRIES, props.getAi().getMaxRetries()));
        return cfg;
    }

    /** ASR 生效配置（独立于 GLM，未配置时保持演示模式）。 */
    public AsrConfig effectiveAsr() {
        AsrConfig cfg = new AsrConfig();
        String provider = configs.get(K_ASR_PROVIDER);
        cfg.setProvider(provider == null || provider.isEmpty() ? "mock" : provider);
        cfg.setApiKey(configs.get(K_ASR_KEY) == null ? "" : configs.get(K_ASR_KEY));
        String base = configs.get(K_ASR_BASE);
        if (base != null && !base.isEmpty()) {
            cfg.setBaseUrl(base);
        }
        String model = configs.get(K_ASR_MODEL);
        if (model != null && !model.isEmpty()) {
            cfg.setModel(model);
        }
        String timeout = configs.get(K_ASR_TIMEOUT);
        if (timeout != null && !timeout.isEmpty()) {
            try {
                cfg.setTimeoutSeconds(Math.min(Math.max(Integer.parseInt(timeout.trim()), 5), 60));
            } catch (NumberFormatException ignored) {
                // 保持默认 15s
            }
        }
        return cfg;
    }

    /** 管理端展示用视图：Key 永远脱敏，附带来源与最近一次测试结果。 */
    public Map<String, Object> view() {
        AiConfig cfg = effectiveAi();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("configured", cfg.configured());
        map.put("source", sourceOf());
        map.put("api_key_masked", mask(cfg.getApiKey()));
        map.put("api_key_length", cfg.getApiKey().length());
        map.put("base_url", cfg.getBaseUrl());
        map.put("endpoint", cfg.endpoint());
        map.put("model", cfg.getModel());
        map.put("vl_model", cfg.getVlModel());
        map.put("timeout_seconds", cfg.getTimeoutSeconds());
        map.put("proxy", cfg.getProxy());
        map.put("max_retries", cfg.getMaxRetries());

        String lastTest = configs.get(K_LAST_TEST);
        Object parsed = JsonUtil.readAny(lastTest);
        map.put("last_test", parsed);
        map.put("last_test_at", configs.get(K_LAST_TEST_AT));

        AsrConfig asr = effectiveAsr();
        Map<String, Object> asrView = new LinkedHashMap<>();
        asrView.put("provider", asr.getProvider());
        asrView.put("configured", asr.real());
        asrView.put("api_key_masked", mask(asr.getApiKey()));
        asrView.put("base_url", asr.getBaseUrl());
        asrView.put("model", asr.getModel());
        asrView.put("timeout_seconds", asr.getTimeoutSeconds());
        asrView.put("note", asr.real()
                ? "已接入真实语音识别；未配置的浏览器仍可改用打字。"
                : "当前为演示模式：语音会返回示例文本，不会调用上游。");
        map.put("asr", asrView);

        map.put("note", cfg.configured()
                ? "配置已加载。请点击「测试连接」做一次真实上游调用，只有返回 ok=true 才代表可用。"
                : "尚未配置 API Key，AI 能力会自动降级为本地规则引擎（功能仍完整）。");
        return map;
    }

    public Map<String, Object> saveAi(Map<String, Object> body, String operator) {
        String apiKey = str(body.get("api_key"));
        boolean clearKey = Boolean.parseBoolean(str(body.get("clear_key")));
        String baseUrl = str(body.get("base_url"));
        String model = str(body.get("model"));
        String vlModel = str(body.get("vl_model"));
        String proxy = str(body.get("proxy"));
        Object timeoutObj = body.get("timeout_seconds");
        Object retriesObj = body.get("max_retries");

        if (clearKey) {
            configs.set(K_API_KEY, "", operator);
        } else if (!apiKey.isEmpty() && !apiKey.contains("****")) {
            // 只保存"看起来不像脱敏串"的值，避免把 UI 回显的掩码写回数据库
            configs.set(K_API_KEY, apiKey, operator);
        }
        if (!baseUrl.isEmpty()) {
            if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
                throw ApiException.badRequest("base_url 必须以 http:// 或 https:// 开头");
            }
            configs.set(K_BASE_URL, baseUrl.replaceAll("/+$", ""), operator);
        }
        if (!model.isEmpty()) {
            configs.set(K_MODEL, model, operator);
        }
        if (!vlModel.isEmpty()) {
            configs.set(K_VL_MODEL, vlModel, operator);
        }
        if (timeoutObj != null && !str(timeoutObj).isEmpty()) {
            int t = toInt(timeoutObj, 20);
            if (t < 1 || t > 120) {
                throw ApiException.badRequest("timeout_seconds 需在 1~120 之间");
            }
            configs.set(K_TIMEOUT, String.valueOf(t), operator);
        }
        if (retriesObj != null && !str(retriesObj).isEmpty()) {
            int r = toInt(retriesObj, 1);
            if (r < 0 || r > 3) {
                throw ApiException.badRequest("max_retries 需在 0~3 之间");
            }
            configs.set(K_RETRIES, String.valueOf(r), operator);
        }
        if (body.containsKey("proxy")) {
            configs.set(K_PROXY, proxy, operator);
        }

        // ---- ASR 配置（与 GLM 独立，未配置则保持演示模式）----
        String asrProvider = str(body.get("asr_provider"));
        String asrKey = str(body.get("asr_api_key"));
        boolean asrClearKey = Boolean.parseBoolean(str(body.get("asr_clear_key")));
        String asrBase = str(body.get("asr_base_url"));
        String asrModel = str(body.get("asr_model"));
        Object asrTimeout = body.get("asr_timeout_seconds");
        if (!asrProvider.isEmpty()) {
            if (!"mock".equals(asrProvider) && !"openai".equals(asrProvider)) {
                throw ApiException.badRequest("asr_provider 仅支持 mock / openai");
            }
            configs.set(K_ASR_PROVIDER, asrProvider, operator);
        }
        if (asrClearKey) {
            configs.set(K_ASR_KEY, "", operator);
        } else if (!asrKey.isEmpty() && !asrKey.contains("****")) {
            configs.set(K_ASR_KEY, asrKey, operator);
        }
        if (!asrBase.isEmpty()) {
            if (!asrBase.startsWith("http://") && !asrBase.startsWith("https://")) {
                throw ApiException.badRequest("asr_base_url 必须以 http:// 或 https:// 开头");
            }
            configs.set(K_ASR_BASE, asrBase.replaceAll("/+$", ""), operator);
        }
        if (!asrModel.isEmpty()) {
            configs.set(K_ASR_MODEL, asrModel, operator);
        }
        if (asrTimeout != null && !str(asrTimeout).isEmpty()) {
            int t = toInt(asrTimeout, 15);
            if (t < 5 || t > 60) {
                throw ApiException.badRequest("asr_timeout_seconds 需在 5~60 之间");
            }
            configs.set(K_ASR_TIMEOUT, String.valueOf(t), operator);
        }

        Map<String, Object> auditDetail = new LinkedHashMap<>();
        auditDetail.put("base_url", baseUrl);
        auditDetail.put("model", model);
        auditDetail.put("vl_model", vlModel);
        auditDetail.put("timeout_seconds", timeoutObj);
        auditDetail.put("proxy", proxy);
        auditDetail.put("key_changed", !apiKey.isEmpty() || clearKey);
        audit.write("ai_config_update", "ai_config", JsonUtil.write(auditDetail), operator);

        Map<String, Object> result = view();
        result.put("saved", true);
        result.put("restart_required", false);
        return result;
    }

    /**
     * 真实连通性测试：用最小请求打一次上游，返回可操作的诊断。
     * 可选 override 允许"先测后存"（不写库），方便管理员试不同模型。
     */
    public Map<String, Object> testAi(Map<String, Object> override, String operator) {
        AiConfig cfg = effectiveAi();
        if (override != null) {
            if (!str(override.get("api_key")).isEmpty() && !str(override.get("api_key")).contains("****")) {
                cfg.setApiKey(str(override.get("api_key")));
            }
            if (!str(override.get("base_url")).isEmpty()) {
                cfg.setBaseUrl(str(override.get("base_url")).replaceAll("/+$", ""));
            }
            if (!str(override.get("model")).isEmpty()) {
                cfg.setModel(str(override.get("model")));
            }
            if (!str(override.get("proxy")).isEmpty()) {
                cfg.setProxy(str(override.get("proxy")));
            }
            if (override.get("timeout_seconds") != null) {
                cfg.setTimeoutSeconds(toInt(override.get("timeout_seconds"), cfg.getTimeoutSeconds()));
            }
        }

        GlmClient.GlmResult r = glm.chat(cfg,
                "你是连通性测试助手。只回复两个字符：正常",
                "ping", 0.0, "config_test");

        audit.writeAiLog("config_test", r.isOk(), r.getHttpStatus() == 0 ? null : r.getHttpStatus(),
                r.getLatencyMs(), r.getModel(), r.getErrorCode(), r.getErrorMessage(), operator);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", r.isOk());
        result.put("http_status", r.getHttpStatus());
        result.put("latency_ms", r.getLatencyMs());
        result.put("model", r.getModel());
        result.put("endpoint", cfg.endpoint());
        result.put("reply", r.getText());
        result.put("error_code", r.getErrorCode());
        result.put("error_message", r.getErrorMessage());
        result.put("attempts", r.getAttempts());
        result.put("diagnosis", diagnose(r));
        result.put("suggestion", suggestion(r));
        result.put("key_length", cfg.getApiKey().length());
        result.put("proxy", cfg.getProxy());
        result.put("tested_at", TimeUtil.nowIso());

        configs.set(K_LAST_TEST, JsonUtil.write(result), operator);
        configs.set(K_LAST_TEST_AT, TimeUtil.nowIso(), operator);
        audit.write("ai_config_test", "ai_config",
                JsonUtil.write(simple(r.isOk(), r.getHttpStatus(), r.getErrorCode())), operator);
        return result;
    }

    /** 匹配权重（申报书中的多要素加权，默认 AHP 初值，可在管理端调整）。 */
    public double[] matchWeights() {
        double skill = doublePick("match.weight.skill", 0.35);
        double credit = doublePick("match.weight.credit", 0.30);
        double rate = doublePick("match.weight.completion", 0.20);
        double avail = doublePick("match.weight.availability", 0.15);
        double sum = skill + credit + rate + avail;
        if (sum <= 0) {
            return new double[]{0.35, 0.30, 0.20, 0.15};
        }
        return new double[]{skill / sum, credit / sum, rate / sum, avail / sum};
    }

    public Map<String, Object> matchWeightView() {
        double[] w = matchWeights();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("skill", round4(w[0]));
        map.put("credit", round4(w[1]));
        map.put("completion", round4(w[2]));
        map.put("availability", round4(w[3]));
        map.put("source", configs.get("match.weight.skill") == null ? "default(AHP 初值)" : "database");
        return map;
    }

    public Map<String, Object> saveMatchWeights(Map<String, Object> body, String operator) {
        double skill = toDouble(body.get("skill"), 0.35);
        double credit = toDouble(body.get("credit"), 0.30);
        double completion = toDouble(body.get("completion"), 0.20);
        double availability = toDouble(body.get("availability"), 0.15);
        if (skill < 0 || credit < 0 || completion < 0 || availability < 0
                || skill + credit + completion + availability <= 0) {
            throw ApiException.badRequest("权重必须为非负数且总和大于 0");
        }
        // 权重是"专家打分"的产物，调整必须留下依据，否则答辩时无法解释为什么这么定
        String reason = body.get("adjust_reason") == null ? "" : String.valueOf(body.get("adjust_reason")).trim();
        if (reason.length() < 2) {
            throw ApiException.badRequest("请填写调整依据（例如：复核 20 单后发现技能权重偏低）");
        }
        Map<String, Object> before = matchWeightView();
        configs.set("match.weight.skill", String.valueOf(skill), operator);
        configs.set("match.weight.credit", String.valueOf(credit), operator);
        configs.set("match.weight.completion", String.valueOf(completion), operator);
        configs.set("match.weight.availability", String.valueOf(availability), operator);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("before", before);
        detail.put("after", matchWeightView());
        detail.put("reason", reason);
        audit.write("match_weight_update", "match_weights", JsonUtil.write(detail), operator);
        Map<String, Object> result = matchWeightView();
        result.put("saved", true);
        result.put("adjust_reason", reason);
        return result;
    }

    private String sourceOf() {
        if (configs.get(K_API_KEY) != null) {
            return "database";
        }
        if (props.getAi().getApiKey() != null && !props.getAi().getApiKey().isEmpty()) {
            return "env";
        }
        return "none";
    }

    private String pick(String key, String fallback) {
        String v = configs.get(key);
        return v == null || v.trim().isEmpty() ? fallback : v.trim();
    }

    private int intPick(String key, int fallback) {
        String v = configs.get(key);
        if (v == null || v.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private double doublePick(String key, double fallback) {
        String v = configs.get(key);
        if (v == null || v.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Double.parseDouble(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String diagnose(GlmClient.GlmResult r) {
        if (r.isOk()) {
            return "连接正常：上游已返回内容，模型可用。";
        }
        String code = r.getErrorCode() == null ? "" : r.getErrorCode();
        switch (code) {
            case "NO_KEY":
                return "未配置 API Key：请填写 Key 后重试，或保持空值使用规则引擎降级模式。";
            case "INVALID_API_KEY":
                return "API Key 无效（401）：Key 可能已过期、被删除，或复制时缺失/多带了字符。";
            case "FORBIDDEN":
                return "无权限（403）：该 Key 未开通此模型，或账号被限制。";
            case "MODEL_NOT_FOUND":
                return "模型不存在或已下线（上游返回 400/404）：模型名可能拼写错误或该模型已停用。";
            case "RATE_LIMITED":
                return "限流或并发超限（429/1302）：请检查账户并发限制，稍后重试。";
            case "INSUFFICIENT_QUOTA":
                return "账户额度不足（1113）：请充值或更换可用模型。";
            case "TIMEOUT":
                return "请求超时：网络到上游不稳定，或超时阈值过小。";
            case "CONNECT_ERROR":
                return "无法连接上游：本机网络/防火墙拦截，或代理配置不正确。";
            case "DNS_ERROR":
                return "域名解析失败：检查 DNS 或代理设置。";
            case "SSL_ERROR":
                return "TLS/证书校验失败：可能存在中间人代理或系统证书过期。";
            case "UPSTREAM_ERROR":
                return "上游 5xx：服务方临时故障，稍后重试或换模型。";
            default:
                return "调用失败：" + (r.getErrorMessage().isEmpty() ? code : r.getErrorMessage());
        }
    }

    private static String suggestion(GlmClient.GlmResult r) {
        if (r.isOk()) {
            return "无需处理。建议保存配置后到「发布求助」页验证智能解析是否显示 AI 模式。";
        }
        switch (r.getErrorCode() == null ? "" : r.getErrorCode()) {
            case "NO_KEY":
                return "在 https://open.bigmodel.cn 创建 API Key，粘贴后点击保存并测试。";
            case "INVALID_API_KEY":
                return "重新复制完整 Key（形如 xxxxxxxx.xxxxxxxx），确认无空格/引号；仍失败请重新生成。";
            case "MODEL_NOT_FOUND":
                return "改填 glm-4-flash、glm-4-plus 或 glm-4.5-flash 后重新测试。";
            case "RATE_LIMITED":
                return "查看账户额度与限流策略，降低并发或更换模型。";
            case "INSUFFICIENT_QUOTA":
                return "到智谱开放平台充值，或改用免费额度内的模型（如 glm-4-flash）。";
            case "TIMEOUT":
                return "把超时调到 30~60 秒；若走代理，确认代理可用；公司网络请配置 ai.proxy。";
            case "CONNECT_ERROR":
            case "DNS_ERROR":
            case "SSL_ERROR":
                return "确认本机可访问 open.bigmodel.cn；需要代理时在「HTTP 代理」填 http://host:port。";
            case "UPSTREAM_ERROR":
                return "等待 1~2 分钟后重试；持续失败请查看智谱开放平台状态页。";
            default:
                return "把 error_message 反馈给管理员，或先用规则引擎模式完成业务流程。";
        }
    }

    private static Map<String, Object> simple(boolean ok, int status, String code) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("ok", ok);
        map.put("http_status", status);
        map.put("error_code", code);
        return map;
    }

    private static String mask(String key) {
        if (key == null || key.isEmpty()) {
            return "";
        }
        if (key.length() <= 10) {
            return "****";
        }
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v).trim();
    }

    private static int toInt(Object v, int fallback) {
        try {
            return Integer.parseInt(String.valueOf(v).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static double toDouble(Object v, double fallback) {
        try {
            return Double.parseDouble(String.valueOf(v).trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
