package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.common.PasswordUtil;
import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.AuditLog;
import com.jnu.campus.mutual.domain.CreditLedger;
import com.jnu.campus.mutual.domain.CreditRule;
import com.jnu.campus.mutual.domain.RiskRule;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.domain.WorkOrder;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.OrderRepository;
import com.jnu.campus.mutual.repository.RuleRepository;
import com.jnu.campus.mutual.repository.UserRepository;

import lombok.Data;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 运营管理：风险规则 / 复核 / 官方任务 / 订单 / 用户 / 积分规则 / 看板 / 审计。
 * 所有写操作都留痕（audit_logs），规则改动版本自增。
 */
@Service
public class AdminService {

    private static final List<String> CREDIT_EVENTS = Arrays.asList("publish", "accept", "complete", "rate");

    private final OrderRepository orders;
    private final UserRepository users;
    private final RuleRepository rules;
    private final AuditRepository audit;
    private final OrderService orderService;
    private final RiskService riskService;

    public AdminService(OrderRepository orders, UserRepository users, RuleRepository rules,
                        AuditRepository audit, OrderService orderService, RiskService riskService) {
        this.orders = orders;
        this.users = users;
        this.rules = rules;
        this.audit = audit;
        this.orderService = orderService;
        this.riskService = riskService;
    }

    // ============================================================
    // 风险规则
    // ============================================================

    public Map<String, Object> riskRules() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (RiskRule r : rules.riskRules()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("dimension", r.getDimension());
            m.put("condition", r.getCondition());
            m.put("level", r.getLevel());
            m.put("action", r.getAction());
            m.put("official_channel_ref", r.getOfficialChannelRef());
            m.put("version", r.getVersion());
            m.put("updated_by", r.getUpdatedBy());
            m.put("adjust_reason", r.getAdjustReason());
            m.put("updated_at", TimeUtil.toIso(r.getUpdatedAt()));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        return out;
    }

    @Transactional
    public Map<String, Object> createRiskRule(RiskRuleIn in, String operator) {
        validateRiskRule(in);
        RiskRule r = new RiskRule();
        r.setDimension(in.getDimension());
        r.setCondition(in.getCondition().trim());
        r.setLevel(in.getLevel());
        r.setAction(in.getAction());
        r.setOfficialChannelRef(in.getOfficialChannelRef());
        r.setAdjustReason(in.getAdjustReason());
        r.setUpdatedBy(operator);
        long id = rules.insertRiskRule(r);
        audit.write("risk_rule_create", "risk_rule:" + r.getCondition(), JsonUtil.write(in), operator);
        return mapOf("id", id);
    }

    @Transactional
    public Map<String, Object> updateRiskRule(long id, RiskRuleIn in, String operator) {
        RiskRule old = rules.riskRule(id);
        if (old == null) {
            throw ApiException.notFound("规则不存在");
        }
        validateRiskRule(in);
        RiskRule r = new RiskRule();
        r.setDimension(in.getDimension());
        r.setCondition(in.getCondition().trim());
        r.setLevel(in.getLevel());
        r.setAction(in.getAction());
        r.setOfficialChannelRef(in.getOfficialChannelRef());
        r.setAdjustReason(in.getAdjustReason());
        r.setUpdatedBy(operator);
        rules.updateRiskRule(id, r);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("old", mapOf("level", old.getLevel(), "action", old.getAction(), "condition", old.getCondition()));
        detail.put("new", in);
        detail.put("reason", in.getAdjustReason());
        audit.write("risk_rule_update", "risk_rule:" + id, JsonUtil.write(detail), operator);
        return mapOf("id", id, "version", rules.riskRuleVersion(id));
    }

    @Transactional
    public Map<String, Object> deleteRiskRule(long id, String operator) {
        RiskRule r = rules.riskRule(id);
        if (r == null) {
            throw ApiException.notFound("规则不存在");
        }
        audit.write("risk_rule_delete", "risk_rule:" + id,
                JsonUtil.write(mapOf("condition", r.getCondition(), "level", r.getLevel())), operator);
        rules.deleteRiskRule(id);
        return mapOf("deleted", id);
    }

    private void validateRiskRule(RiskRuleIn in) {
        if (!Arrays.asList("L1", "L2", "L3").contains(in.getLevel())) {
            throw ApiException.badRequest("level 必须是 L1/L2/L3");
        }
        if (!Arrays.asList("auto_publish", "warn_manual_review", "block_and_guide").contains(in.getAction())) {
            throw ApiException.badRequest("action 必须是 auto_publish / warn_manual_review / block_and_guide");
        }
        if (in.getCondition() == null || in.getCondition().trim().isEmpty()) {
            throw ApiException.badRequest("condition 不能为空");
        }
        try {
            riskService.validate(in.getCondition());
        } catch (RuntimeException e) {
            throw ApiException.badRequest("条件表达式无法解析：" + e.getMessage()
                    + "（支持 == / != / in / and / or / not / 括号）");
        }
    }

    // ============================================================
    // 人工复核
    // ============================================================

    public Map<String, Object> reviewQueue() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrder o : orders.reviewQueue()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("work_order_no", o.getWorkOrderNo());
            m.put("title", o.getTitle());
            m.put("task_type", o.getTaskType());
            m.put("urgency", o.getUrgency());
            m.put("location", o.getLocation());
            m.put("risk_level", o.getRiskLevel());
            m.put("risk_confidence", o.getRiskConfidence());
            m.put("transcript", o.getTranscript());
            m.put("status", o.getStatus());
            m.put("created_at", TimeUtil.toIso(o.getCreatedAt()));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("items", items);
        return out;
    }

    @Transactional
    public Map<String, Object> reviewDecide(long orderId, String decision, String newLevel,
                                            String opinion, String operator) {
        WorkOrder o = orderService.require(orderId);
        if (!DomainEnums.PENDING_REVIEW.equals(o.getStatus())) {
            throw ApiException.badRequest("工单状态为 " + o.getStatus() + "，不在待复核队列");
        }
        String afterLevel = newLevel != null && !newLevel.isEmpty() ? newLevel : o.getRiskLevel();
        if ("reclassify".equals(decision) && !Arrays.asList("L1", "L2", "L3").contains(afterLevel)) {
            throw ApiException.badRequest("new_level 必须是 L1/L2/L3");
        }

        List<Object> records = orderService.reviewRecords(o.getReviewRecordJson());
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("operator", operator);
        record.put("decision", decision);
        record.put("opinion", opinion == null ? "" : opinion);
        record.put("time", TimeUtil.nowIso());
        record.put("before_level", o.getRiskLevel());
        record.put("after_level", afterLevel);
        records.add(record);
        orders.setReviewRecord(o.getId(), JsonUtil.write(records));

        if ("approve".equals(decision)) {
            orderService.transition(o, DomainEnums.PUBLISHED, operator);
        } else if ("reject".equals(decision)) {
            orders.markBlocked(o.getId(), "人工复核驳回：" + (opinion == null ? "" : opinion), operator, "");
            orderService.transition(o, DomainEnums.BLOCKED, operator);
        } else if ("reclassify".equals(decision)) {
            orders.updateRiskLevel(o.getId(), afterLevel);
            if ("L3".equals(afterLevel)) {
                orders.markBlocked(o.getId(), "人工改判 L3 拦截：" + (opinion == null ? "" : opinion), operator, "");
                orderService.transition(o, DomainEnums.BLOCKED, operator);
            } else {
                orderService.transition(o, DomainEnums.PUBLISHED, operator);
            }
        } else {
            throw ApiException.badRequest("decision 必须是 approve/reject/reclassify");
        }

        audit.write("manual_review", o.getWorkOrderNo(), JsonUtil.write(record), operator);
        WorkOrder saved = orders.findById(o.getId());
        return mapOf("id", saved.getId(), "status", saved.getStatus(), "risk_level", saved.getRiskLevel(),
                "review_record", orderService.reviewRecords(saved.getReviewRecordJson()));
    }

    // ============================================================
    // 官方任务
    // ============================================================

    @Transactional
    public Map<String, Object> createOfficialTask(OfficialTaskIn in, String operator) {
        if (in.getTitle() == null || in.getTitle().trim().isEmpty()) {
            throw ApiException.badRequest("标题不能为空");
        }
        WorkOrder o = new WorkOrder();
        o.setWorkOrderNo(String.format("OF%s%04d", java.time.LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                (orders.countAll() + 1) % 10000));
        o.setTenantId(in.getTenantId() == null || in.getTenantId().isEmpty() ? "default" : in.getTenantId());
        o.setRequesterId(0);
        o.setTitle(in.getTitle().trim());
        o.setTaskType(in.getTaskType() == null || in.getTaskType().isEmpty() ? "讲座会务" : in.getTaskType());
        o.setUrgency("普通");
        o.setDescription(in.getDescription() == null ? "" : in.getDescription());
        o.setLocation(in.getLocation() == null ? "" : in.getLocation());
        o.setTimeSlot(in.getTimeSlot() == null ? "" : in.getTimeSlot());
        o.setTranscript("");
        o.setRiskLevel("L1");
        o.setRiskConfidence(1.0);
        o.setStatus(DomainEnums.PUBLISHED);
        o.setOfficial(true);
        long id = orders.insert(o);
        audit.write("official_task_create", o.getWorkOrderNo(), JsonUtil.write(in), operator);
        return mapOf("id", id, "work_order_no", o.getWorkOrderNo(), "status", DomainEnums.PUBLISHED);
    }

    public Map<String, Object> officialTasks() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrder o : orders.officialTasks()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("work_order_no", o.getWorkOrderNo());
            m.put("title", o.getTitle());
            m.put("task_type", o.getTaskType());
            m.put("location", o.getLocation());
            m.put("time_slot", o.getTimeSlot());
            m.put("description", o.getDescription());
            m.put("status", o.getStatus());
            m.put("created_at", TimeUtil.toIso(o.getCreatedAt()));
            items.add(m);
        }
        return mapOf("items", items);
    }

    // ============================================================
    // 订单管理
    // ============================================================

    public Map<String, Object> adminOrders(String status, String riskLevel, String keyword, Boolean official,
                                           int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = Math.max(page - 1, 0) * safeSize;
        List<WorkOrder> rows = orders.adminList(status, riskLevel, keyword, official, offset, safeSize);
        Map<Long, String> names = orderService.nameMap();
        Map<Long, String> usernames = new LinkedHashMap<>();
        for (User u : users.list(0, 1000, null)) {
            usernames.put(u.getId(), u.getUsername());
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (WorkOrder o : rows) {
            Map<String, Object> dto = orderService.dto(o, names.getOrDefault(o.getRequesterId(), ""));
            dto.put("requester", usernames.getOrDefault(o.getRequesterId(), String.valueOf(o.getRequesterId())));
            items.add(dto);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", orders.adminCount(status, riskLevel, keyword, official));
        out.put("items", items);
        return out;
    }

    public Map<String, Object> adminOrderDetail(long id) {
        WorkOrder o = orderService.require(id);
        Map<String, Object> dto = orderService.dto(o, orderService.requesterName(o.getRequesterId()));
        User u = users.findById(o.getRequesterId());
        dto.put("requester", u == null ? "" : u.getUsername());
        return dto;
    }

    @Transactional
    public Map<String, Object> adminCancel(long id, String reason, String operator) {
        WorkOrder o = orderService.require(id);
        if (Arrays.asList(DomainEnums.BLOCKED, DomainEnums.EVALUATED, DomainEnums.CANCELLED).contains(o.getStatus())) {
            throw ApiException.badRequest("当前状态 " + o.getStatus() + " 不可取消");
        }
        orders.updateStatus(id, DomainEnums.CANCELLED);
        orders.markBlocked(id, "管理员取消：" + (reason == null ? "" : reason), operator, "");
        audit.write("admin_cancel", o.getWorkOrderNo(), JsonUtil.write(mapOf("reason", reason)), operator);
        return mapOf("id", id, "status", DomainEnums.CANCELLED);
    }

    // ============================================================
    // 用户管理
    // ============================================================

    @Transactional
    public Map<String, Object> createUser(UserCreateIn in, String operator) {
        if (in.getUsername() == null || in.getUsername().trim().isEmpty()) {
            throw ApiException.badRequest("用户名不能为空");
        }
        if (in.getPassword() == null || in.getPassword().length() < 6) {
            throw ApiException.badRequest("密码至少 6 位");
        }
        if (!DomainEnums.ROLES.contains(in.getRole())) {
            throw ApiException.badRequest("role 必须是 student/senior/admin");
        }
        if (users.findByUsername(in.getUsername().trim()) != null) {
            throw ApiException.badRequest("用户名已存在");
        }
        long id = users.insert(in.getUsername().trim(), PasswordUtil.hash(in.getPassword()),
                in.getRealName() == null ? "" : in.getRealName(), in.getRole(),
                in.getTenantId() == null || in.getTenantId().isEmpty() ? "default" : in.getTenantId());
        audit.write("user_create", in.getUsername(),
                JsonUtil.write(mapOf("role", in.getRole(), "tenant_id", in.getTenantId())), operator);
        return mapOf("id", id, "username", in.getUsername(), "role", in.getRole());
    }

    @Transactional
    public Map<String, Object> editUser(long id, UserEditIn in, String operator) {
        User u = users.findById(id);
        if (u == null) {
            throw ApiException.notFound("用户不存在");
        }
        if (in.getRole() != null && !DomainEnums.ROLES.contains(in.getRole())) {
            throw ApiException.badRequest("role 必须是 student/senior/admin");
        }
        users.update(id, in.getRealName(), in.getRole(), in.getIsActive(), in.getTenantId());

        Map<String, Object> changes = new LinkedHashMap<>();
        if (in.getRealName() != null) {
            changes.put("real_name", in.getRealName());
        }
        if (in.getRole() != null) {
            changes.put("role", in.getRole());
        }
        if (in.getIsActive() != null) {
            changes.put("is_active", in.getIsActive());
        }
        if (in.getTenantId() != null) {
            changes.put("tenant_id", in.getTenantId());
        }
        if (in.getCreditDelta() != null && in.getCreditDelta() != 0) {
            users.adjustCredit(id, in.getCreditDelta());
            audit.writeLedger(id, null, "admin_adjust", null, null, in.getCreditDelta(),
                    in.getCreditReason() == null || in.getCreditReason().isEmpty()
                            ? "管理员调整" : in.getCreditReason(), operator);
            changes.put("credit_delta", in.getCreditDelta());
        }
        audit.write("user_edit", u.getUsername(), JsonUtil.write(changes), operator);
        User saved = users.findById(id);
        return mapOf("id", saved.getId(), "username", saved.getUsername(), "real_name", saved.getRealName(),
                "role", saved.getRole(), "is_active", saved.isActive(), "credit_score", saved.getCreditScore());
    }

    public Map<String, Object> listUsers(int page, int size, String tenantId) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = Math.max(page - 1, 0) * safeSize;
        List<Map<String, Object>> items = new ArrayList<>();
        for (User u : users.list(offset, safeSize, tenantId)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("real_name", u.getRealName());
            m.put("role", u.getRole());
            m.put("tenant_id", u.getTenantId());
            m.put("credit_score", u.getCreditScore());
            m.put("is_active", u.isActive());
            m.put("created_at", TimeUtil.toIso(u.getCreatedAt()));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", users.count(tenantId));
        out.put("items", items);
        return out;
    }

    // ============================================================
    // 积分规则 / 流水
    // ============================================================

    public Map<String, Object> creditRules() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (CreditRule r : rules.creditRules()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("rule_code", r.getRuleCode());
            m.put("event", r.getEvent());
            m.put("condition", r.getCondition());
            m.put("delta", r.getDelta());
            m.put("enabled", r.isEnabled());
            m.put("version", r.getVersion());
            items.add(m);
        }
        return mapOf("items", items);
    }

    @Transactional
    public Map<String, Object> createCreditRule(CreditRuleIn in, String operator) {
        validateCreditRule(in);
        if (rules.findByCode(in.getRuleCode()) != null) {
            throw ApiException.badRequest("规则编码已存在");
        }
        CreditRule r = new CreditRule();
        r.setRuleCode(in.getRuleCode());
        r.setEvent(in.getEvent());
        r.setCondition(in.getCondition());
        r.setDelta(in.getDelta());
        r.setEnabled(in.getEnabled() == null || in.getEnabled());
        r.setUpdatedBy(operator);
        long id = rules.insertCreditRule(r);
        audit.write("credit_rule_create", in.getRuleCode(), JsonUtil.write(in), operator);
        return mapOf("id", id);
    }

    @Transactional
    public Map<String, Object> updateCreditRule(long id, CreditRuleIn in, String operator) {
        CreditRule old = rules.creditRule(id);
        if (old == null) {
            throw ApiException.notFound("规则不存在");
        }
        validateCreditRule(in);
        CreditRule r = new CreditRule();
        r.setRuleCode(in.getRuleCode());
        r.setEvent(in.getEvent());
        r.setCondition(in.getCondition());
        r.setDelta(in.getDelta());
        r.setEnabled(in.getEnabled() == null || in.getEnabled());
        r.setUpdatedBy(operator);
        rules.updateCreditRule(id, r);
        audit.write("credit_rule_update", in.getRuleCode(), JsonUtil.write(in), operator);
        return mapOf("id", id, "version", rules.creditRuleVersion(id));
    }

    @Transactional
    public Map<String, Object> deleteCreditRule(long id, String operator) {
        CreditRule r = rules.creditRule(id);
        if (r == null) {
            throw ApiException.notFound("规则不存在");
        }
        audit.write("credit_rule_delete", r.getRuleCode(), JsonUtil.write(mapOf("delta", r.getDelta())), operator);
        rules.deleteCreditRule(id);
        return mapOf("deleted", id);
    }

    private void validateCreditRule(CreditRuleIn in) {
        if (in.getRuleCode() == null || in.getRuleCode().trim().isEmpty()) {
            throw ApiException.badRequest("rule_code 不能为空");
        }
        if (!CREDIT_EVENTS.contains(in.getEvent())) {
            throw ApiException.badRequest("event 必须是 publish/accept/complete/rate");
        }
        if (in.getDelta() == null) {
            throw ApiException.badRequest("delta 不能为空");
        }
    }

    public Map<String, Object> creditLedger(Long userId, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = Math.max(page - 1, 0) * safeSize;
        Map<Long, String> names = new LinkedHashMap<>();
        for (User u : users.list(0, 1000, null)) {
            names.put(u.getId(), u.getUsername());
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (CreditLedger l : audit.ledgerAll(userId, offset, safeSize)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("user_id", l.getUserId());
            m.put("user", names.getOrDefault(l.getUserId(), String.valueOf(l.getUserId())));
            m.put("order_id", l.getOrderId());
            m.put("event", l.getEvent());
            m.put("delta", l.getDelta());
            m.put("remark", l.getRemark());
            m.put("operator", l.getOperator());
            m.put("created_at", TimeUtil.toIso(l.getCreatedAt()));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", audit.ledgerCount(userId));
        out.put("items", items);
        return out;
    }

    // ============================================================
    // 看板 / 审计
    // ============================================================

    public Map<String, Object> dashboard() {
        Map<String, Integer> byStatus = orders.countByStatus();
        Map<String, Integer> byLevel = orders.countByRiskLevel();
        Map<String, int[]> rawTrend = orders.trendSince(LocalDate.now().minusDays(6).toString());

        Map<String, Object> trend = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            String day = LocalDate.now().minusDays(6 - i).toString();
            int[] v = rawTrend.get(day);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("created", v == null ? 0 : v[0]);
            item.put("blocked", v == null ? 0 : v[1]);
            trend.put(day, item);
        }

        int totalOrders = orders.countAll();
        int pending = byStatus.getOrDefault(DomainEnums.PENDING_REVIEW, 0);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total_users", users.count(null));
        out.put("total_orders", totalOrders);
        out.put("today_orders", ((Number) ((Map<?, ?>) trend.get(LocalDate.now().toString())).get("created")).intValue());
        out.put("orders_by_status", byStatus);
        out.put("orders_by_risk_level", byLevel);
        out.put("pending_review", pending);
        out.put("blocked", byStatus.getOrDefault(DomainEnums.BLOCKED, 0));
        out.put("official_tasks", orders.countOfficial());
        out.put("credit_flows", audit.ledgerCount(null));
        out.put("trend_7d", trend);
        out.put("review_ratio", totalOrders == 0 ? 0 : round4(pending * 1.0 / totalOrders));
        out.put("blocked_l3", orders.countBlockedByLevel("L3"));
        out.put("review_changed", countReviewChanged());
        out.put("review_avg_hours", avgReviewHours());
        out.put("pending_oldest_hours", Math.round(orders.pendingOldestHours() * 10) / 10.0);
        out.put("ai_health", audit.aiStats(24));
        out.put("generated_at", TimeUtil.nowIso());
        return out;
    }

    private int countReviewChanged() {
        int changed = 0;
        for (AuditLog l : audit.list("manual_review", 0, 500)) {
            Object parsed = JsonUtil.readAny(l.getDetailJson());
            if (!(parsed instanceof Map)) {
                continue;
            }
            Object before = ((Map<?, ?>) parsed).get("before_level");
            Object after = ((Map<?, ?>) parsed).get("after_level");
            if (before != null && after != null && !String.valueOf(before).equals(String.valueOf(after))) {
                changed++;
            }
        }
        return changed;
    }

    /** 历史复核平均耗时（小时），取最近 200 条有复核记录的工单。 */
    private double avgReviewHours() {
        double sum = 0;
        int n = 0;
        for (WorkOrder o : orders.recentReviewed(200)) {
            java.time.LocalDateTime created = TimeUtil.parseDb(o.getCreatedAt());
            List<Object> records = orderService.reviewRecords(o.getReviewRecordJson());
            if (created == null || records.isEmpty()) {
                continue;
            }
            Object last = records.get(records.size() - 1);
            if (!(last instanceof Map)) {
                continue;
            }
            Object time = ((Map<?, ?>) last).get("time");
            java.time.LocalDateTime at = TimeUtil.parseDb(String.valueOf(time).replace('T', ' '));
            if (at == null || at.isBefore(created)) {
                continue;
            }
            sum += java.time.Duration.between(created, at).toMinutes() / 60.0;
            n++;
        }
        return n == 0 ? 0 : Math.round(sum / n * 10) / 10.0;
    }

    public Map<String, Object> auditLogs(String action, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 500);
        int offset = Math.max(page - 1, 0) * safeSize;
        List<Map<String, Object>> items = new ArrayList<>();
        for (AuditLog l : audit.list(action, offset, safeSize)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("action", l.getAction());
            m.put("target", l.getTarget());
            m.put("detail", JsonUtil.readAny(l.getDetailJson()));
            m.put("operator", l.getOperator());
            m.put("created_at", TimeUtil.toIso(l.getCreatedAt()));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", audit.count(action));
        out.put("items", items);
        return out;
    }

    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    // ============================================================
    // 规则试跑（只读）
    // ============================================================

    public Map<String, Object> riskPreview(RiskRuleIn in, int limit) {
        String condition = in.getCondition() == null ? "" : in.getCondition().trim();
        if (condition.isEmpty()) {
            throw ApiException.badRequest("条件不能为空");
        }
        try {
            riskService.validate(condition);
        } catch (RuntimeException e) {
            throw ApiException.badRequest("规则语法有误：" + e.getMessage());
        }
        int safeLimit = Math.min(Math.max(limit, 10), 200);
        // 试跑只看"还可能被规则影响"的工单：已拦截/已评价/已取消属于终态，不再有意义
        List<WorkOrder> sample = new ArrayList<>();
        for (WorkOrder o : orders.adminList(null, null, null, null, 0, safeLimit * 2)) {
            if (DomainEnums.BLOCKED.equals(o.getStatus()) || DomainEnums.EVALUATED.equals(o.getStatus())
                    || DomainEnums.CANCELLED.equals(o.getStatus())) {
                continue;
            }
            sample.add(o);
            if (sample.size() >= safeLimit) {
                break;
            }
        }
        int hits = 0;
        int changed = 0;
        List<Map<String, Object>> samples = new ArrayList<>();
        for (WorkOrder o : sample) {
            boolean hit;
            try {
                hit = riskService.matches(condition, o.getTaskType(), o.getUrgency(), "校内");
            } catch (RuntimeException e) {
                continue;
            }
            if (!hit) {
                continue;
            }
            hits++;
            RiskService.RiskDecision current = riskService.decide(o.getTaskType(), o.getUrgency(), "校内");
            boolean diff = in.getLevel() != null && !in.getLevel().isEmpty()
                    && !in.getLevel().equals(current.getLevel());
            if (diff) {
                changed++;
            }
            if (samples.size() < 8) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", o.getId());
                m.put("work_order_no", o.getWorkOrderNo());
                m.put("title", o.getTitle());
                m.put("task_type", o.getTaskType());
                m.put("urgency", o.getUrgency());
                m.put("current_level", current.getLevel());
                m.put("new_level", in.getLevel());
                m.put("changed", diff);
                samples.add(m);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sample_size", sample.size());
        out.put("hits", hits);
        out.put("hit_ratio", sample.isEmpty() ? 0 : round4(hits * 1.0 / sample.size()));
        out.put("changed", changed);
        out.put("samples", samples);
        return out;
    }

    // ============================================================
    // 信用申诉
    // ============================================================

    public Map<String, Object> appeals(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int offset = Math.max(page - 1, 0) * safeSize;
        List<Map<String, Object>> items = new ArrayList<>();
        for (AuditLog log : audit.appeals(offset, safeSize)) {
            Map<String, Object> m = new LinkedHashMap<>();
            long ledgerId = parseLedgerId(log.getTarget());
            CreditLedger ledger = ledgerId > 0 ? audit.ledgerById(ledgerId) : null;
            User user = ledger == null ? null : users.findById(ledger.getUserId());
            @SuppressWarnings("unchecked")
            Map<String, Object> detail = JsonUtil.readAny(log.getDetailJson()) instanceof Map
                    ? (Map<String, Object>) JsonUtil.readAny(log.getDetailJson()) : new LinkedHashMap<>();
            m.put("ledger_id", ledgerId);
            m.put("user_id", ledger == null ? null : ledger.getUserId());
            m.put("user_name", user == null ? "" : (user.getRealName() == null || user.getRealName().isEmpty()
                    ? user.getUsername() : user.getRealName()));
            m.put("event", ledger == null ? "" : ledger.getEvent());
            m.put("delta", ledger == null ? 0 : ledger.getDelta());
            m.put("remark", ledger == null ? "" : ledger.getRemark());
            m.put("reason", detail.get("reason"));
            m.put("appealed_at", TimeUtil.toIso(log.getCreatedAt()));
            AuditLog decision = audit.latestDecision(log.getTarget());
            if (decision == null) {
                m.put("status", "pending");
            } else {
                @SuppressWarnings("unchecked")
                Map<String, Object> d = JsonUtil.readAny(decision.getDetailJson()) instanceof Map
                        ? (Map<String, Object>) JsonUtil.readAny(decision.getDetailJson()) : new LinkedHashMap<>();
                m.put("status", String.valueOf(d.getOrDefault("decision", "handled")));
                m.put("opinion", d.getOrDefault("opinion", ""));
                m.put("adjust", d.getOrDefault("adjust", 0));
                m.put("decided_at", TimeUtil.toIso(decision.getCreatedAt()));
                m.put("decided_by", decision.getOperator());
            }
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", audit.appealCount());
        out.put("items", items);
        return out;
    }

    @Transactional
    public Map<String, Object> decideAppeal(long ledgerId, String decision, String opinion,
                                            Integer adjust, String operator) {
        CreditLedger ledger = audit.ledgerById(ledgerId);
        if (ledger == null) {
            throw ApiException.notFound("流水不存在");
        }
        if (!"accept".equals(decision) && !"reject".equals(decision)) {
            throw ApiException.badRequest("decision 必须是 accept / reject");
        }
        if (opinion == null || opinion.trim().isEmpty()) {
            throw ApiException.badRequest("请填写处理意见");
        }
        String target = "ledger:" + ledgerId;
        if (!audit.existsAppeal(target)) {
            throw ApiException.badRequest("该流水没有待处理的申诉");
        }
        if (audit.latestDecision(target) != null) {
            throw ApiException.conflict("该申诉已处理，请勿重复提交");
        }
        int max = Math.abs(ledger.getDelta());
        int delta = 0;
        if ("accept".equals(decision)) {
            int req = adjust == null || adjust == 0 ? max : Math.abs(adjust);
            if (req > max) {
                throw ApiException.badRequest("最多恢复到原流水分值 " + max);
            }
            delta = ledger.getDelta() < 0 ? req : -req;
            if (delta != 0) {
                audit.writeLedger(ledger.getUserId(), ledger.getOrderId(), "appeal_adjust", null, null, delta,
                        "申诉采纳：调整流水 #" + ledgerId + "（原 " + ledger.getDelta() + " 分）", operator);
                users.adjustCredit(ledger.getUserId(), delta);
            }
        }
        Map<String, Object> detail = mapOf("decision", decision, "opinion", opinion.trim(), "adjust", delta);
        audit.write("credit_appeal_decision", target, JsonUtil.write(detail), operator);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ledger_id", ledgerId);
        out.put("status", decision);
        out.put("adjust", delta);
        return out;
    }

    private static long parseLedgerId(String target) {
        if (target == null || !target.startsWith("ledger:")) {
            return -1;
        }
        try {
            return Long.parseLong(target.substring("ledger:".length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ============================================================
    // 导出
    // ============================================================

    public String exportOrdersCsv(String status, String riskLevel, String keyword, Boolean official, int limit,
                                  String operator) {
        int safe = Math.min(Math.max(limit, 1), 5000);
        List<WorkOrder> rows = orders.adminList(status, riskLevel, keyword, official, 0, safe + 1);
        if (rows.size() > safe) {
            throw ApiException.badRequest("导出结果超过 " + safe + " 条，请缩小筛选范围后重试，不要截断后假装导出成功");
        }
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("工单号,标题,类型,紧急程度,地点,时间,风险等级,状态,发布者ID,承接人ID,创建时间\n");
        for (WorkOrder o : rows) {
            sb.append(csv(o.getWorkOrderNo())).append(',')
                    .append(csv(o.getTitle())).append(',')
                    .append(csv(o.getTaskType())).append(',')
                    .append(csv(o.getUrgency())).append(',')
                    .append(csv(o.getLocation())).append(',')
                    .append(csv(o.getTimeSlot())).append(',')
                    .append(csv(o.getRiskLevel())).append(',')
                    .append(csv(o.getStatus())).append(',')
                    .append(o.getRequesterId()).append(',')
                    .append(o.getVolunteerId() == null ? "" : o.getVolunteerId()).append(',')
                    .append(csv(TimeUtil.toIso(o.getCreatedAt()))).append('\n');
        }
        // 导出即披露数据，必须留痕：谁、按什么条件、导出了多少行
        audit.write("export_orders", "export:orders", JsonUtil.write(mapOf(
                "status", status == null ? "" : status,
                "risk_level", riskLevel == null ? "" : riskLevel,
                "keyword", keyword == null ? "" : keyword,
                "official", official == null ? "" : official,
                "rows", rows.size())), operator);
        return sb.toString();
    }

    public String exportAuditCsv(String action, int limit, String operator) {
        int safe = Math.min(Math.max(limit, 1), 5000);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("时间,动作,对象,操作人,详情\n");
        List<AuditLog> rows = audit.list(action, 0, safe + 1);
        if (rows.size() > safe) {
            throw ApiException.badRequest("导出结果超过 " + safe + " 条，请先按动作筛选后再导出");
        }
        for (AuditLog l : rows) {
            sb.append(csv(TimeUtil.toIso(l.getCreatedAt()))).append(',')
                    .append(csv(l.getAction())).append(',')
                    .append(csv(l.getTarget())).append(',')
                    .append(csv(l.getOperator())).append(',')
                    .append(csv(l.getDetailJson())).append('\n');
        }
        audit.write("export_audit", "export:audit", JsonUtil.write(mapOf(
                "action", action == null ? "" : action, "rows", rows.size())), operator);
        return sb.toString();
    }

    /** 批量收口前的预检：只读，返回将被关闭的条数。 */
    public Map<String, Object> staleCount(int days) {
        int safeDays = Math.max(days, 1);
        return mapOf("days", safeDays, "count", orders.countStalePublished(safeDays));
    }

    private static String csv(String s) {
        String v = s == null ? "" : s.replace("\"", "\"\"");
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v + "\"";
        }
        return v;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    // ============================================================
    // 请求体
    // ============================================================

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RiskRuleIn {
        private String dimension = "task_type";
        private String condition;
        private String level;
        private String action;
        private String officialChannelRef = "";
        private String adjustReason = "";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class OfficialTaskIn {
        private String title;
        private String taskType = "讲座会务";
        private String description = "";
        private String location = "";
        private String timeSlot = "";
        private String tenantId = "default";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class UserCreateIn {
        private String username;
        private String password;
        private String realName = "";
        private String role = "student";
        private String tenantId = "default";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class UserEditIn {
        private String realName;
        private String role;
        private Boolean isActive;
        private String tenantId;
        private Integer creditDelta;
        private String creditReason = "";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class CreditRuleIn {
        private String ruleCode;
        private String event;
        private String condition = "守约";
        private Integer delta;
        private Boolean enabled = true;
    }
}
