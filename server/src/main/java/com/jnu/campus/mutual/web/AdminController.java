package com.jnu.campus.mutual.web;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.service.AdminService;
import com.jnu.campus.mutual.service.OrderService;
import lombok.Data;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AdminService admin;
    private final OrderService orders;

    public AdminController(AdminService admin, OrderService orders) {
        this.admin = admin;
        this.orders = orders;
    }

    // ---------------- 风险规则 ----------------

    @GetMapping("/risk-rules")
    public Map<String, Object> riskRules() {
        return admin.riskRules();
    }

    @PostMapping("/risk-rules")
    public Map<String, Object> createRiskRule(@RequestBody AdminService.RiskRuleIn body) {
        return admin.createRiskRule(body, AuthContext.require().getUsername());
    }

    @PutMapping("/risk-rules/{id}")
    public Map<String, Object> updateRiskRule(@PathVariable long id,
                                              @RequestBody AdminService.RiskRuleIn body) {
        return admin.updateRiskRule(id, body, AuthContext.require().getUsername());
    }

    @DeleteMapping("/risk-rules/{id}")
    public Map<String, Object> deleteRiskRule(@PathVariable long id) {
        return admin.deleteRiskRule(id, AuthContext.require().getUsername());
    }

    /** 规则试跑：只读，不改任何数据。 */
    @PostMapping("/risk-rules/preview")
    public Map<String, Object> previewRiskRule(@RequestBody AdminService.RiskRuleIn body,
                                               @RequestParam(defaultValue = "50") int limit) {
        return admin.riskPreview(body, limit);
    }

    // ---------------- 人工复核 ----------------

    @GetMapping("/review-queue")
    public Map<String, Object> reviewQueue() {
        return admin.reviewQueue();
    }

    @PostMapping("/review-queue/{id}/decide")
    public Map<String, Object> decide(@PathVariable long id, @RequestBody ReviewDecideIn body) {
        return admin.reviewDecide(id, body.getDecision(), body.getNewLevel(), body.getOpinion(),
                AuthContext.require().getUsername());
    }

    // ---------------- 官方任务 ----------------

    @PostMapping("/official-tasks")
    public Map<String, Object> createOfficialTask(@RequestBody AdminService.OfficialTaskIn body) {
        return admin.createOfficialTask(body, AuthContext.require().getUsername());
    }

    @GetMapping("/official-tasks")
    public Map<String, Object> officialTasks() {
        return admin.officialTasks();
    }

    // ---------------- 订单管理 ----------------

    @GetMapping("/orders")
    public Map<String, Object> orders(@RequestParam(required = false) String status,
                                      @RequestParam(required = false) String risk_level,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) Boolean is_official,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return admin.adminOrders(status, risk_level, keyword, is_official, page, size);
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> orderDetail(@PathVariable long id) {
        return admin.adminOrderDetail(id);
    }

    @PostMapping("/orders/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable long id,
                                      @RequestBody(required = false) CancelIn body) {
        return admin.adminCancel(id, body == null ? "" : body.getReason(),
                AuthContext.require().getUsername());
    }

    /** 批量关闭超过 N 天仍无人接单的工单。 */
    @PostMapping("/orders/close-stale")
    public Map<String, Object> closeStale(@RequestParam(defaultValue = "30") int days) {
        return orders.closeStale(days, AuthContext.require());
    }

    /** 批量收口预检：先告诉管理员会影响多少条，再决定是否执行。 */
    @GetMapping("/orders/stale-count")
    public Map<String, Object> staleCount(@RequestParam(defaultValue = "30") int days) {
        return admin.staleCount(days);
    }

    // ---------------- 信用申诉 ----------------

    @GetMapping("/appeals")
    public Map<String, Object> appeals(@RequestParam(defaultValue = "1") int page,
                                       @RequestParam(defaultValue = "20") int size) {
        return admin.appeals(page, size);
    }

    @PostMapping("/appeals/{ledgerId}/decide")
    public Map<String, Object> decideAppeal(@PathVariable long ledgerId,
                                            @RequestBody AppealDecideIn body) {
        return admin.decideAppeal(ledgerId, body.getDecision(), body.getOpinion(),
                body.getAdjust(), AuthContext.require().getUsername());
    }

    // ---------------- 用户 ----------------

    @PostMapping("/users")
    public Map<String, Object> createUser(@RequestBody AdminService.UserCreateIn body) {
        return admin.createUser(body, AuthContext.require().getUsername());
    }

    @PutMapping("/users/{id}")
    public Map<String, Object> editUser(@PathVariable long id,
                                        @RequestBody AdminService.UserEditIn body) {
        return admin.editUser(id, body, AuthContext.require().getUsername());
    }

    // ---------------- 积分规则 / 流水 ----------------

    @GetMapping("/credit-rules")
    public Map<String, Object> creditRules() {
        return admin.creditRules();
    }

    @PostMapping("/credit-rules")
    public Map<String, Object> createCreditRule(@RequestBody AdminService.CreditRuleIn body) {
        return admin.createCreditRule(body, AuthContext.require().getUsername());
    }

    @PutMapping("/credit-rules/{id}")
    public Map<String, Object> updateCreditRule(@PathVariable long id,
                                                @RequestBody AdminService.CreditRuleIn body) {
        return admin.updateCreditRule(id, body, AuthContext.require().getUsername());
    }

    @DeleteMapping("/credit-rules/{id}")
    public Map<String, Object> deleteCreditRule(@PathVariable long id) {
        return admin.deleteCreditRule(id, AuthContext.require().getUsername());
    }

    @GetMapping("/credit-ledger")
    public Map<String, Object> creditLedger(@RequestParam(required = false) Long user_id,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return admin.creditLedger(user_id, page, size);
    }

    // ---------------- 看板 / 审计 ----------------

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard() {
        return admin.dashboard();
    }

    @GetMapping("/audit-logs")
    public Map<String, Object> auditLogs(@RequestParam(required = false) String action,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "50") int size) {
        return admin.auditLogs(action, page, size);
    }

    @GetMapping("/export/orders.csv")
    public org.springframework.http.ResponseEntity<byte[]> exportOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String risk_level,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean is_official,
            @RequestParam(defaultValue = "2000") int limit) {
        String csv = admin.exportOrdersCsv(status, risk_level, keyword, is_official, limit,
                AuthContext.require().getUsername());
        return csvResponse("orders", csv);
    }

    @GetMapping("/export/audit.csv")
    public org.springframework.http.ResponseEntity<byte[]> exportAudit(
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "2000") int limit) {
        String csv = admin.exportAuditCsv(action, limit, AuthContext.require().getUsername());
        return csvResponse("audit", csv);
    }

    private static org.springframework.http.ResponseEntity<byte[]> csvResponse(String name, String csv) {
        byte[] body = csv.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String filename = name + "-" + java.time.LocalDate.now() + ".csv";
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + filename + "\"")
                .header(org.springframework.http.HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .body(body);
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class AppealDecideIn {
        private String decision;
        private String opinion = "";
        private Integer adjust;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ReviewDecideIn {
        private String decision;
        private String newLevel;
        private String opinion = "";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CancelIn {
        private String reason;
    }
}
