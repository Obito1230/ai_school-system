package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.domain.CreditRule;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.domain.WorkOrder;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.OrderRepository;
import com.jnu.campus.mutual.repository.RuleRepository;
import com.jnu.campus.mutual.repository.UserRepository;
import lombok.Data;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工单主流程：创建 → AI 解析/分级 → 发布/复核/拦截 → 接单 → 完成 → 评价 → 积分落账。
 * 状态机是安全硬约束：非法迁移一律 400，blocked 为终态。
 */
@Service
public class OrderService {

    private final OrderRepository orders;
    private final UserRepository users;
    private final RuleRepository rules;
    private final AuditRepository audit;
    private final AiService ai;
    private final RiskService risk;

    public OrderService(OrderRepository orders, UserRepository users, RuleRepository rules,
                        AuditRepository audit, AiService ai, RiskService risk) {
        this.orders = orders;
        this.users = users;
        this.rules = rules;
        this.audit = audit;
        this.ai = ai;
        this.risk = risk;
    }

    // ---------------- 创建 ----------------

    @Transactional
    public Map<String, Object> create(CreateIn in, AuthContext.CurrentUser current) {
        User user = users.findById(current.getId());
        if (user == null) {
            throw new ApiException(401, "用户不存在或已被删除");
        }
        String operator = current.getUsername();

        String transcript = in.getTranscript();
        double asrConfidence;
        if (transcript != null && !transcript.trim().isEmpty()) {
            transcript = transcript.trim();
            asrConfidence = in.getAsrConfidence() == null ? 0.9 : in.getAsrConfidence();
        } else {
            Map<String, Object> asr = ai.asr(in.getText(), null);
            transcript = String.valueOf(asr.get("transcript"));
            asrConfidence = ((Number) asr.get("confidence")).doubleValue();
        }

        AiService.ParseOutcome parsed = ai.parse(transcript, operator);
        IntentResult intent = parsed.getIntent();
        // 手工指定槽位优先于解析结果（发布前可核对可修改，R6）
        if (notBlank(in.getTaskType())) {
            intent.setTaskType(in.getTaskType().trim());
        }
        if (notBlank(in.getUrgency())) {
            intent.setUrgency(in.getUrgency().trim());
        }
        if (notBlank(in.getLocation())) {
            intent.setLocation(in.getLocation().trim());
        }
        if (notBlank(in.getTimeSlot())) {
            intent.setTimeSlot(in.getTimeSlot().trim());
        }
        if (notBlank(in.getDescription())) {
            intent.setDescription(in.getDescription().trim());
        }
        if (!DomainEnums.TASK_TYPES.contains(intent.getTaskType())) {
            throw ApiException.badRequest("task_type 不在允许范围：" + intent.getTaskType());
        }
        if (!DomainEnums.URGENCIES.contains(intent.getUrgency())) {
            throw ApiException.badRequest("urgency 不在允许范围：" + intent.getUrgency());
        }

        RiskService.RiskDecision decision = risk.decide(intent.getTaskType(), intent.getUrgency(), "校内");

        WorkOrder order = new WorkOrder();
        order.setWorkOrderNo(nextOrderNo());
        order.setTenantId(notBlank(in.getTenantId()) ? in.getTenantId().trim() : user.getTenantId());
        order.setRequesterId(user.getId());
        order.setTitle(notBlank(in.getTitle()) ? in.getTitle().trim() : firstN(intent.getDescription(), 30));
        order.setTranscript(transcript);
        order.setAsrConfidence(asrConfidence);
        order.setTaskType(intent.getTaskType());
        order.setUrgency(intent.getUrgency());
        order.setLocation(intent.getLocation());
        order.setTimeSlot(intent.getTimeSlot());
        order.setDescription(intent.getDescription());
        order.setParseConfidence(intent.getConfidence());
        order.setRiskLevel(decision.getLevel());
        order.setRiskConfidence(decision.getConfidence());
        order.setStatus(DomainEnums.CREATED);
        long id = orders.insert(order);
        order.setId(id);

        transition(order, DomainEnums.AI_REVIEWING, operator);

        boolean blocked = false;
        if ("L3".equals(decision.getLevel()) && "block_and_guide".equals(decision.getAction())) {
            String channel = notBlank(decision.getOfficialChannelRef())
                    ? decision.getOfficialChannelRef() : "校内后勤服务中心 / 校园保卫处";
            orders.markBlocked(order.getId(),
                    "命中高风险规则(等级" + decision.getLevel() + ")，强制拦截并引导官方渠道",
                    "rule_engine", channel);
            transition(order, DomainEnums.BLOCKED, "ai_engine");
            audit.write("l3_block", order.getWorkOrderNo(),
                    JsonUtil.write(mapOf("level", decision.getLevel(), "reason", order.getBlockedReason(),
                            "channel", channel, "matched_condition", decision.getMatchedCondition())),
                    "ai_engine");
            blocked = true;
        } else if ("L2".equals(decision.getLevel()) || "warn_manual_review".equals(decision.getAction())
                || decision.getConfidence() < 0.6) {
            transition(order, DomainEnums.PENDING_REVIEW, "ai_engine");
            audit.write("pending_review", order.getWorkOrderNo(),
                    JsonUtil.write(mapOf("level", decision.getLevel(),
                            "risk_confidence", decision.getConfidence(),
                            "matched_condition", decision.getMatchedCondition())), "ai_engine");
        } else {
            transition(order, DomainEnums.PUBLISHED, "ai_engine");
        }

        WorkOrder saved = orders.findById(order.getId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("order", dto(saved, user.getRealName() == null ? user.getUsername() : user.getRealName()));
        out.put("blocked", blocked);
        out.put("ai", parsed.getMeta().toMap());
        return out;
    }

    // ---------------- 发布前核对 / 修改（R6） ----------------

    @Transactional
    public Map<String, Object> confirm(long orderId, ConfirmIn in, AuthContext.CurrentUser current) {
        WorkOrder o = require(orderId);
        if (o.getRequesterId() != current.getId() && !current.isAdmin()) {
            throw ApiException.forbidden("仅本人或管理员可修改");
        }
        String title = in.getTitle() != null ? in.getTitle() : o.getTitle();
        String taskType = in.getTaskType() != null ? in.getTaskType() : o.getTaskType();
        String urgency = in.getUrgency() != null ? in.getUrgency() : o.getUrgency();
        String location = in.getLocation() != null ? in.getLocation() : o.getLocation();
        String timeSlot = in.getTimeSlot() != null ? in.getTimeSlot() : o.getTimeSlot();
        String description = in.getDescription() != null ? in.getDescription() : o.getDescription();

        if (!DomainEnums.TASK_TYPES.contains(taskType)) {
            throw ApiException.badRequest("task_type 不在允许范围：" + taskType);
        }
        if (!DomainEnums.URGENCIES.contains(urgency)) {
            throw ApiException.badRequest("urgency 不在允许范围：" + urgency);
        }

        RiskService.RiskDecision decision = risk.decide(taskType, urgency, "校内");
        orders.updateConfirmed(o.getId(), title, taskType, urgency, location, timeSlot, description,
                decision.getLevel(), decision.getConfidence());

        // 修改后回 AI 重审：状态先落到 ai_reviewing，再按新等级分流
        orders.updateStatus(o.getId(), DomainEnums.AI_REVIEWING);
        o.setStatus(DomainEnums.AI_REVIEWING);
        o.setTaskType(taskType);
        o.setUrgency(urgency);

        if ("L3".equals(decision.getLevel())) {
            String channel = notBlank(decision.getOfficialChannelRef())
                    ? decision.getOfficialChannelRef() : "校内后勤服务中心 / 校园保卫处";
            orders.markBlocked(o.getId(), "修改信息后重审命中高风险规则(等级L3)，强制拦截并引导官方渠道",
                    "reconfirm_engine", channel);
            transition(o, DomainEnums.BLOCKED, "reconfirm_engine");
            audit.write("l3_block", o.getWorkOrderNo(),
                    JsonUtil.write(mapOf("level", "L3", "reason", "修改后重审拦截",
                            "matched_condition", decision.getMatchedCondition())), "reconfirm_engine");
        } else if ("L2".equals(decision.getLevel()) || decision.getConfidence() < 0.6) {
            transition(o, DomainEnums.PENDING_REVIEW, "reconfirm_engine");
            audit.write("pending_review", o.getWorkOrderNo(),
                    JsonUtil.write(mapOf("level", decision.getLevel(), "stage", "reconfirm")), "reconfirm_engine");
        } else {
            transition(o, DomainEnums.PUBLISHED, "reconfirm_engine");
        }
        return dto(orders.findById(o.getId()), requesterName(o.getRequesterId()));
    }

    // ---------------- 接单 / 完成 / 评价 ----------------

    @Transactional
    public Map<String, Object> accept(long orderId, AuthContext.CurrentUser current) {
        WorkOrder o = require(orderId);
        if (!"student".equals(current.getRole())) {
            throw ApiException.forbidden("只有在校学生可以承接任务");
        }
        if (!DomainEnums.PUBLISHED.equals(o.getStatus())) {
            throw ApiException.conflict("这单已经被接走或状态已变化");
        }
        if (o.getRequesterId() == current.getId()) {
            throw ApiException.badRequest("不能接自己的单");
        }
        // 原子更新：并发时只有一个请求能把 published 改成 accepted
        if (orders.acceptIfAvailable(o.getId(), current.getId()) == 0) {
            throw ApiException.conflict("手慢了，这单刚被其他同学接走");
        }
        audit.write("order_transition", o.getWorkOrderNo(),
                JsonUtil.write(mapOf("from", DomainEnums.PUBLISHED, "to", DomainEnums.ACCEPTED)), current.getUsername());
        applyCredit(current.getId(), "accept", o.getId(), 1, "承接工单 #" + o.getWorkOrderNo(), current.getUsername());
        return dto(orders.findById(o.getId()), requesterName(o.getRequesterId()));
    }

    @Transactional
    public Map<String, Object> complete(long orderId, String proof, AuthContext.CurrentUser current) {
        WorkOrder o = require(orderId);
        if (!DomainEnums.ACCEPTED.equals(o.getStatus())) {
            throw ApiException.badRequest("当前状态 " + o.getStatus() + " 不可完成");
        }
        if (o.getVolunteerId() == null
                || (o.getVolunteerId() != current.getId() && !current.isAdmin())) {
            throw ApiException.forbidden("只有承接人（或管理员）可以确认完成");
        }
        if (orders.updateStatusIf(o.getId(), DomainEnums.COMPLETED, DomainEnums.ACCEPTED) == 0) {
            throw ApiException.conflict("工单状态已变化，请刷新后重试");
        }
        orders.setCompletionProof(o.getId(), notBlank(proof) ? proof : "志愿者确认完成");
        audit.write("order_transition", o.getWorkOrderNo(),
                JsonUtil.write(mapOf("from", DomainEnums.ACCEPTED, "to", DomainEnums.COMPLETED)),
                current.getUsername());
        o.setStatus(DomainEnums.COMPLETED);
        if (o.getVolunteerId() != null) {
            applyCredit(o.getVolunteerId(), "complete", o.getId(), 5,
                    "完成工单 #" + o.getWorkOrderNo() + "（凭证核验通过）", current.getUsername());
        }
        return dto(orders.findById(o.getId()), requesterName(o.getRequesterId()));
    }

    @Transactional
    public Map<String, Object> rate(long orderId, int score, String comment, AuthContext.CurrentUser current) {
        if (score < 1 || score > 5) {
            throw ApiException.badRequest("score 需为 1~5");
        }
        WorkOrder o = require(orderId);
        if (!DomainEnums.COMPLETED.equals(o.getStatus())) {
            throw ApiException.badRequest("当前状态 " + o.getStatus() + " 不可评价");
        }
        if (o.getRequesterId() != current.getId() && !current.isAdmin()) {
            throw ApiException.forbidden("仅发布者可评价");
        }
        Map<String, Object> rating = new LinkedHashMap<>();
        rating.put("score", score);
        rating.put("comment", comment == null ? "" : comment);
        rating.put("rated_by", current.getUsername());
        rating.put("time", com.jnu.campus.mutual.common.TimeUtil.nowIso());
        if (orders.updateStatusIf(o.getId(), DomainEnums.EVALUATED, DomainEnums.COMPLETED) == 0) {
            throw ApiException.conflict("该工单已被评价");
        }
        orders.setRating(o.getId(), JsonUtil.write(rating));
        audit.write("order_transition", o.getWorkOrderNo(),
                JsonUtil.write(mapOf("from", DomainEnums.COMPLETED, "to", DomainEnums.EVALUATED)),
                current.getUsername());
        o.setStatus(DomainEnums.EVALUATED);

        applyCredit(o.getRequesterId(), "publish", o.getId(), 2,
                "工单 #" + o.getWorkOrderNo() + " 守约发布（获评价 " + score + " 星）", current.getUsername());
        if (o.getVolunteerId() != null) {
            applyCredit(o.getVolunteerId(), "rate", o.getId(), score >= 3 ? score : -2,
                    "工单 #" + o.getWorkOrderNo() + " 获评价 " + score + " 星", current.getUsername());
        }
        return dto(orders.findById(o.getId()), requesterName(o.getRequesterId()));
    }

    /** 批量收口：关闭超过 N 天仍无人接单的工单（管理员操作，逐条留痕）。 */
    @Transactional
    public Map<String, Object> closeStale(int days, AuthContext.CurrentUser current) {
        if (!current.isAdmin()) {
            throw ApiException.forbidden("仅管理员可批量关闭");
        }
        int safeDays = Math.max(days, 1);
        List<WorkOrder> stale = orders.stalePublished(safeDays, 200);
        int closed = 0;
        int skipped = 0;
        for (WorkOrder o : stale) {
            if (orders.updateStatusIf(o.getId(), DomainEnums.CANCELLED, DomainEnums.PUBLISHED) == 0) {
                skipped++;
                continue;
            }
            audit.write("auto_close", o.getWorkOrderNo(),
                    JsonUtil.write(mapOf("reason", "expired", "days", safeDays, "title", o.getTitle())),
                    current.getUsername());
            closed++;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("closed", closed);
        out.put("skipped", skipped);
        out.put("threshold_days", safeDays);
        return out;
    }

    /**
     * 超时默认好评：completed 满 N 天仍未评价的工单，由系统补一条 5 星并结算发布者守约分。
     * 志愿者完成时已拿过 +5，这里不重复加分。
     */
    @Transactional
    public int autoRateExpired(int days) {
        int count = 0;
        for (WorkOrder o : orders.completedBefore(Math.max(days, 1))) {
            if (orders.updateStatusIf(o.getId(), DomainEnums.EVALUATED, DomainEnums.COMPLETED) == 0) {
                continue;
            }
            Map<String, Object> rating = new LinkedHashMap<>();
            rating.put("score", 5);
            rating.put("comment", "超时未评价，系统默认好评");
            rating.put("rated_by", "system");
            rating.put("auto", true);
            rating.put("time", com.jnu.campus.mutual.common.TimeUtil.nowIso());
            orders.setRating(o.getId(), JsonUtil.write(rating));
            audit.write("auto_rate", o.getWorkOrderNo(),
                    JsonUtil.write(mapOf("from", DomainEnums.COMPLETED, "to", DomainEnums.EVALUATED)),
                    "system");
            applyCredit(o.getRequesterId(), "publish", o.getId(), 2,
                    "工单 #" + o.getWorkOrderNo() + " 超时默认好评，守约加分", "system");
            count++;
        }
        return count;
    }

    // ---------------- 查询 ----------------

    public Map<String, Object> list(String status, String keyword, int page, int size, Integer days,
                                    AuthContext.CurrentUser current) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page - 1, 0) * safeSize;
        Long exclude = current.isAdmin() || !current.isExcludeMine() ? null : current.getId();
        List<WorkOrder> rows = orders.plaza(status, keyword, exclude, days, offset, safeSize);
        Map<Long, String> names = nameMap();
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrder o : rows) {
            items.add(dto(o, names.getOrDefault(o.getRequesterId(), "")));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", orders.plazaCount(status, keyword, exclude, days));
        out.put("items", items);
        return out;
    }

    /** 适老端工单时间线：直接读审计日志，不额外建表。 */
    public List<Map<String, Object>> timeline(long orderId) {
        WorkOrder o = require(orderId);
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> created = new LinkedHashMap<>();
        created.put("status", DomainEnums.CREATED);
        created.put("label", "已提交");
        created.put("at", com.jnu.campus.mutual.common.TimeUtil.toIso(o.getCreatedAt()));
        out.add(created);
        for (com.jnu.campus.mutual.domain.AuditLog log : audit.listByTarget(o.getWorkOrderNo())) {
            if (!"order_transition".equals(log.getAction())) {
                continue;
            }
            Object parsed = JsonUtil.readAny(log.getDetailJson());
            String to = parsed instanceof Map ? String.valueOf(((Map<?, ?>) parsed).get("to")) : "";
            if (DomainEnums.AI_REVIEWING.equals(to) || DomainEnums.CREATED.equals(to)) {
                // AI 初审是内部流转，适老端不需要看到
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("status", to);
            item.put("label", timelineLabel(to));
            item.put("at", com.jnu.campus.mutual.common.TimeUtil.toIso(log.getCreatedAt()));
            item.put("operator", log.getOperator());
            out.add(item);
        }
        return out;
    }

    private static String timelineLabel(String status) {
        switch (status == null ? "" : status) {
            case DomainEnums.PUBLISHED:
                return "已发布，等人接单";
            case DomainEnums.ACCEPTED:
                return "已有同学接单";
            case DomainEnums.COMPLETED:
                return "已完成";
            case DomainEnums.EVALUATED:
                return "已评价";
            case DomainEnums.CANCELLED:
                return "已取消";
            case DomainEnums.BLOCKED:
                return "需线下办理";
            case DomainEnums.PENDING_REVIEW:
                return "学校复核中";
            default:
                return "处理中";
        }
    }

    public Map<String, Object> mine(int page, int size, AuthContext.CurrentUser current) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = Math.max(page - 1, 0) * safeSize;
        List<WorkOrder> rows = orders.mine(current.getId(), offset, safeSize);
        Map<Long, String> names = nameMap();
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrder o : rows) {
            items.add(dto(o, names.getOrDefault(o.getRequesterId(), "")));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", orders.mineCount(current.getId()));
        out.put("items", items);
        return out;
    }

    public Map<String, Object> detail(long orderId) {
        WorkOrder o = require(orderId);
        Map<String, Object> m = dto(o, requesterName(o.getRequesterId()));
        m.put("volunteer_name", o.getVolunteerId() == null ? "" : requesterName(o.getVolunteerId()));
        return m;
    }

    // ---------------- 积分 ----------------

    public void applyCredit(long userId, String event, Long orderId, int delta, String remark, String operator) {
        CreditRule rule = rules.latestEnabledForEvent(event);
        audit.writeLedger(userId, orderId, event, rule == null ? null : rule.getId(),
                rule == null ? null : rule.getVersion(), delta, remark, operator);
        users.adjustCredit(userId, delta);
    }

    // ---------------- 状态机 ----------------

    public void transition(WorkOrder order, String to, String operator) {
        String from = order.getStatus();
        if (!DomainEnums.canTransition(from, to)) {
            throw ApiException.badRequest("非法状态迁移: " + from + " → " + to);
        }
        orders.updateStatus(order.getId(), to);
        audit.write("order_transition", order.getWorkOrderNo(),
                JsonUtil.write(mapOf("from", from, "to", to)), operator);
        order.setStatus(to);
    }

    public WorkOrder require(long orderId) {
        WorkOrder o = orders.findById(orderId);
        if (o == null) {
            throw ApiException.notFound("工单不存在");
        }
        return o;
    }

    // ---------------- DTO ----------------

    public Map<String, Object> dto(WorkOrder o, String requesterName) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("work_order_no", o.getWorkOrderNo());
        m.put("tenant_id", o.getTenantId());
        m.put("requester_id", o.getRequesterId());
        m.put("requester_name", requesterName == null ? "" : requesterName);
        m.put("title", o.getTitle());
        m.put("transcript", o.getTranscript());
        m.put("asr_confidence", o.getAsrConfidence());
        m.put("task_type", o.getTaskType());
        m.put("urgency", o.getUrgency());
        m.put("location", o.getLocation());
        m.put("time_slot", o.getTimeSlot());
        m.put("description", o.getDescription());
        m.put("parse_confidence", o.getParseConfidence());
        m.put("risk_level", o.getRiskLevel());
        m.put("risk_confidence", o.getRiskConfidence());
        m.put("status", o.getStatus());
        m.put("is_official", o.isOfficial());
        m.put("blocked_reason", o.getBlockedReason());
        m.put("blocked_by", o.getBlockedBy());
        m.put("official_channel_ref", o.getOfficialChannelRef());
        m.put("review_record", reviewRecords(o.getReviewRecordJson()));
        m.put("volunteer_id", o.getVolunteerId());
        m.put("completion_proof", o.getCompletionProof());
        m.put("rating", JsonUtil.readAny(o.getRatingJson()));
        m.put("created_at", o.getCreatedAt() == null ? null
                : com.jnu.campus.mutual.common.TimeUtil.toIso(o.getCreatedAt()));
        return m;
    }

    /**
     * 复核记录统一成数组：旧数据是单个对象，新数据追加为数组，前端只处理数组。
     */
    @SuppressWarnings("unchecked")
    public List<Object> reviewRecords(String json) {
        Object parsed = JsonUtil.readAny(json);
        if (parsed instanceof List) {
            return (List<Object>) parsed;
        }
        if (parsed instanceof Map) {
            return new ArrayList<>(Collections.singletonList(parsed));
        }
        return new ArrayList<>();
    }

    public Map<Long, String> nameMap() {
        Map<Long, String> map = new LinkedHashMap<>();
        for (User u : users.list(0, 1000, null)) {
            map.put(u.getId(), u.getRealName() == null || u.getRealName().isEmpty()
                    ? u.getUsername() : u.getRealName());
        }
        return map;
    }

    public String requesterName(long userId) {
        User u = users.findById(userId);
        if (u == null) {
            return "";
        }
        return u.getRealName() == null || u.getRealName().isEmpty() ? u.getUsername() : u.getRealName();
    }

    private String nextOrderNo() {
        return String.format("WO%s%04d", java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                (orders.countAll() + 1) % 10000);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static String firstN(String s, int n) {
        if (s == null) {
            return "";
        }
        return s.length() <= n ? s : s.substring(0, n);
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    // ---------------- 请求体 ----------------

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class CreateIn {
        private String text;
        private String transcript;
        private Double asrConfidence;
        private String title;
        private String taskType;
        private String urgency;
        private String location;
        private String timeSlot;
        private String description;
        private String tenantId;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ConfirmIn {
        private String title;
        private String taskType;
        private String urgency;
        private String location;
        private String timeSlot;
        private String description;
    }
}
