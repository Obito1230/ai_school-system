package com.jnu.campus.mutual.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.CreditLedger;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.ConfigRepository;
import com.jnu.campus.mutual.repository.UserRepository;
import lombok.Data;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/credits")
public class CreditController {

    /** 申诉窗口：流水产生后 N 天内可申诉，可由管理端 app_configs 覆盖。 */
    private static final String K_APPEAL_DAYS = "appeal.window.days";

    private final UserRepository users;
    private final AuditRepository audit;
    private final ConfigRepository configs;

    public CreditController(UserRepository users, AuditRepository audit, ConfigRepository configs) {
        this.users = users;
        this.audit = audit;
        this.configs = configs;
    }

    @GetMapping("/{userId}")
    public Map<String, Object> credit(@PathVariable long userId) {
        User u = users.findById(userId);
        if (u == null) {
            throw ApiException.notFound("用户不存在");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user_id", u.getId());
        out.put("credit_score", u.getCreditScore());
        return out;
    }

    @GetMapping("/{userId}/ledger")
    public Map<String, Object> ledger(@PathVariable long userId,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        AuthContext.CurrentUser me = AuthContext.require();
        if (me.getId() != userId && !me.isAdmin()) {
            throw ApiException.forbidden("只能查看自己的信用流水");
        }
        if (users.findById(userId) == null) {
            throw ApiException.notFound("用户不存在");
        }
        int safeSize = Math.min(Math.max(size, 1), 200);
        int offset = Math.max(page - 1, 0) * safeSize;
        int windowDays = appealWindowDays();
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        List<Map<String, Object>> items = new ArrayList<>();
        for (CreditLedger l : audit.ledgerByUser(userId, offset, safeSize)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", l.getId());
            m.put("order_id", l.getOrderId());
            m.put("event", l.getEvent());
            m.put("rule_id", l.getRuleId());
            m.put("rule_version", l.getRuleVersion());
            m.put("delta", l.getDelta());
            m.put("remark", l.getRemark());
            m.put("operator", l.getOperator());
            m.put("created_at", TimeUtil.toIso(l.getCreatedAt()));
            String target = "ledger:" + l.getId();
            com.jnu.campus.mutual.domain.AuditLog decision = audit.latestDecision(target);
            m.put("appeal_status", decision != null ? "handled" : (audit.existsAppeal(target) ? "pending" : ""));
            if (decision != null) {
                Object d = JsonUtil.readAny(decision.getDetailJson());
                m.put("appeal_result", d instanceof Map ? ((Map<?, ?>) d).get("decision") : "");
                m.put("appeal_opinion", d instanceof Map ? ((Map<?, ?>) d).get("opinion") : "");
            }
            java.time.LocalDateTime created = TimeUtil.parseDb(l.getCreatedAt());
            java.time.LocalDateTime deadline = created == null ? null : created.plusDays(windowDays);
            m.put("appeal_deadline", deadline == null ? "" : deadline.toLocalDate().toString());
            m.put("appealable", decision == null && !audit.existsAppeal(target)
                    && deadline != null && !now.isAfter(deadline));
            items.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", audit.ledgerCountByUser(userId));
        out.put("items", items);
        return out;
    }

    @PostMapping("/appeal")
    public Map<String, Object> appeal(@RequestBody AppealIn body) {
        if (body.getLedgerId() == null) {
            throw ApiException.badRequest("ledger_id 不能为空");
        }
        if (body.getReason() == null || body.getReason().trim().isEmpty()) {
            throw ApiException.badRequest("请填写申诉理由");
        }
        CreditLedger ledger = audit.ledgerById(body.getLedgerId());
        if (ledger == null) {
            throw ApiException.notFound("流水不存在");
        }
        AuthContext.CurrentUser me = AuthContext.require();
        if (ledger.getUserId() != me.getId()) {
            throw ApiException.forbidden("只能申诉自己的信用流水");
        }
        String target = "ledger:" + ledger.getId();
        if (audit.latestDecision(target) != null) {
            throw ApiException.conflict("该流水已处理，无需重复申诉");
        }
        if (audit.existsAppeal(target)) {
            throw ApiException.conflict("该流水已提交申诉，请等待管理员处理");
        }
        java.time.LocalDateTime created = TimeUtil.parseDb(ledger.getCreatedAt());
        int windowDays = appealWindowDays();
        if (created != null && java.time.LocalDateTime.now().isAfter(created.plusDays(windowDays))) {
            throw ApiException.badRequest("这条流水已超过 " + windowDays + " 天申诉期，如有疑问请联系管理员");
        }
        audit.write("credit_appeal", target,
                JsonUtil.write(mapOf("reason", body.getReason(), "user_id", me.getId())), me.getUsername());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("message", "申诉已登记，待管理员处理");
        out.put("ledger_id", ledger.getId());
        return out;
    }

    private int appealWindowDays() {
        String raw = configs.get(K_APPEAL_DAYS);
        if (raw == null || raw.trim().isEmpty()) {
            return 7;
        }
        try {
            return Math.min(Math.max(Integer.parseInt(raw.trim()), 1), 90);
        } catch (NumberFormatException e) {
            return 7;
        }
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class AppealIn {
        private Long ledgerId;
        private String reason;
    }
}
