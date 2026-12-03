package com.jnu.campus.mutual;

import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.service.ConditionEvaluator;
import com.jnu.campus.mutual.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "app.db-path=target/test-app.db",
        "app.ai.api-key=",
        "app.ai.timeout-seconds=5"
})
class CampusMutualApplicationTests {

    static {
        // 每次测试从空库开始（在 Spring 上下文创建前删除）
        for (String suffix : new String[]{"", "-wal", "-shm"}) {
            try {
                Files.deleteIfExists(Paths.get("target/test-app.db" + suffix));
            } catch (Exception ignored) {
                // ignore
            }
        }
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ConditionEvaluator evaluator;

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------------- 基础 ----------------

    @Test
    void healthAndSeed() {
        Map<?, ?> body = get("/api/health", null, 200);
        assertEquals("ok", body.get("status"));
        Map<?, ?> deep = get("/api/v1/system/health", null, 200);
        assertEquals(true, ((Map<?, ?>) deep.get("db")).get("ok"));
    }

    @Test
    void passwordHashCompatibleWithLegacySeed() {
        // 种子账号由 Java 写入；登录成功说明 PBKDF2 格式与校验一致
        String token = login("admin", "admin123");
        assertNotNull(token);
        get("/api/v1/users/me", token, 200);
    }

    @Test
    void authGuards() {
        assertEquals(401, rest.getForEntity("/api/v1/admin/dashboard", Map.class).getStatusCodeValue());
        String stu = login("stu01", "123456");
        assertEquals(403, getStatus("/api/v1/admin/dashboard", stu));
        assertEquals(200, getStatus("/api/v1/orders", stu));
    }

    @Test
    void publicRegistrationAllowedButAdminRoleRejected() {
        Map<String, Object> ok = post("/api/v1/users", mapOf(
                "username", "stu_reg_01", "password", "123456",
                "real_name", "注册测试", "role", "student", "tenant_id", "信息学院"), null, 200);
        assertEquals("student", ok.get("role"));

        assertEquals(400, postStatus("/api/v1/users", mapOf(
                "username", "stu_reg_02", "password", "123456", "role", "admin"), null));
    }

    // ---------------- 工单主流程 ----------------

    @Test
    void l1FlowCreateAcceptCompleteRate() {
        String stu1 = login("stu01", "123456");
        String stu2 = login("stu02", "123456");

        Map<String, Object> created = post("/api/v1/orders", mapOf(
                "text", "请教高数第二章的习题",
                "task_type", "学业答疑",
                "urgency", "低",
                "description", "请教高数第二章的习题"), stu1, 200);
        assertFalse((Boolean) created.get("blocked"));
        Map<String, Object> order = (Map<String, Object>) created.get("order");
        long id = ((Number) order.get("id")).longValue();
        assertEquals("published", order.get("status"));
        assertEquals("L1", order.get("risk_level"));

        Map<String, Object> accepted = post("/api/v1/orders/" + id + "/accept", null, stu2, 200);
        assertEquals("accepted", accepted.get("status"));

        // 只有承接人（或管理员）能确认完成，发布者本人也不行
        assertEquals(403, postStatus("/api/v1/orders/" + id + "/complete",
                mapOf("proof", "我自己点完成"), stu1));

        Map<String, Object> completed = post("/api/v1/orders/" + id + "/complete",
                mapOf("proof", "已完成讲解"), stu2, 200);
        assertEquals("completed", completed.get("status"));

        Map<String, Object> rated = post("/api/v1/orders/" + id + "/rate",
                mapOf("score", 5, "comment", "讲得很清楚"), stu1, 200);
        assertEquals("evaluated", rated.get("status"));

        // 已是终态：接单返回 409（并发/状态冲突），前端据此提示“已被接走”
        assertEquals(409, postStatus("/api/v1/orders/" + id + "/accept", null, stu2));
    }

    @Test
    void l3HardBlockAndPlazaInvisible() {
        String stu1 = login("stu01", "123456");
        Map<String, Object> created = post("/api/v1/orders", mapOf(
                "text", "请帮我搬运行李到宿舍6号楼"), stu1, 200);
        assertTrue((Boolean) created.get("blocked"));
        Map<String, Object> order = (Map<String, Object>) created.get("order");
        assertEquals("blocked", order.get("status"));
        assertEquals("L3", order.get("risk_level"));
        assertTrue(String.valueOf(order.get("official_channel_ref")).contains("后勤"));

        List<Map<String, Object>> plaza = (List<Map<String, Object>>) get("/api/v1/orders?status=published", stu1, 200).get("items");
        long id = ((Number) order.get("id")).longValue();
        assertTrue(plaza.stream().noneMatch(o -> ((Number) o.get("id")).longValue() == id));
    }

    @Test
    void l2ManualReviewApprove() {
        String stu1 = login("stu01", "123456");
        String admin = login("admin", "admin123");

        Map<String, Object> created = post("/api/v1/orders", mapOf(
                "text", "请人帮我取一份快递",
                "task_type", "代办跑腿",
                "urgency", "普通"), stu1, 200);
        Map<String, Object> order = (Map<String, Object>) created.get("order");
        long id = ((Number) order.get("id")).longValue();
        assertEquals("pending_manual_review", order.get("status"));
        assertEquals("L2", order.get("risk_level"));

        Map<String, Object> queue = get("/api/v1/admin/review-queue", admin, 200);
        assertTrue(((List<?>) queue.get("items")).size() >= 1);

        Map<String, Object> decided = post("/api/v1/admin/review-queue/" + id + "/decide",
                mapOf("decision", "approve", "opinion", "信息完整，同意发布"), admin, 200);
        assertEquals("published", decided.get("status"));

        Map<String, Object> detail = get("/api/v1/orders/" + id, stu1, 200);
        assertTrue(detail.get("review_record") instanceof List);
        assertEquals(1, ((List<?>) detail.get("review_record")).size());
    }

    @Test
    void officialTaskAndDashboard() {
        String admin = login("admin", "admin123");
        Map<String, Object> task = post("/api/v1/admin/official-tasks", mapOf(
                "title", "校运会会务志愿者",
                "task_type", "讲座会务",
                "location", "田径场",
                "time_slot", "周六全天"), admin, 200);
        assertTrue(String.valueOf(task.get("work_order_no")).startsWith("OF"),
                "work_order_no=" + task.get("work_order_no") + " body=" + task);

        Map<String, Object> dashboard = get("/api/v1/admin/dashboard", admin, 200);
        assertTrue(((Number) dashboard.get("total_orders")).intValue() >= 1);
        assertTrue(((Number) dashboard.get("official_tasks")).intValue() >= 1);
        assertNotNull(dashboard.get("trend_7d"));
        assertNotNull(dashboard.get("ai_health"));
    }

    @Test
    void smartMatchIsExplainable() {
        String stu1 = login("stu01", "123456");
        String admin = login("admin", "admin123");
        Map<String, Object> created = post("/api/v1/orders", mapOf(
                "text", "求高数辅导",
                "task_type", "学业答疑",
                "urgency", "低"), stu1, 200);
        long id = ((Number) ((Map<String, Object>) created.get("order")).get("id")).longValue();

        Map<String, Object> match = get("/api/v1/orders/" + id + "/match?limit=3", stu1, 200);
        assertEquals("deterministic-weighted", match.get("engine"));
        Map<?, ?> weights = (Map<?, ?>) match.get("weights");
        assertNotNull(weights.get("skill"));
        List<?> items = (List<?>) match.get("items");
        assertFalse(items.isEmpty());
        Map<?, ?> first = (Map<?, ?>) items.get(0);
        assertNotNull(first.get("score"));
        assertNotNull(first.get("explain"));
        assertFalse(((List<?>) first.get("reasons")).isEmpty());

        // 管理员同样可查看
        assertEquals(200, getStatus("/api/v1/orders/" + id + "/match", admin));
    }

    // ---------------- AI 配置 ----------------

    @Test
    void aiConfigSaveAndRealProbeWithNoKey() {
        String admin = login("admin", "admin123");
        Map<String, Object> cfg = get("/api/v1/system/ai-config", admin, 200);
        assertEquals(false, cfg.get("configured"));

        Map<String, Object> saved = put("/api/v1/system/ai-config", mapOf(
                "base_url", "https://open.bigmodel.cn/api/paas/v4",
                "model", "glm-4-flash",
                "vl_model", "glm-4v-flash",
                "timeout_seconds", 30,
                "max_retries", 0), admin, 200);
        assertEquals(true, saved.get("saved"));
        assertEquals(false, saved.get("restart_required"));
        assertEquals(30, ((Number) saved.get("timeout_seconds")).intValue());

        // 无 Key 时真实探测必须明确返回 NO_KEY，而不是抛 500 / 谎报成功
        Map<String, Object> probe = post("/api/v1/system/ai-config/test", mapOf(), admin, 200);
        assertEquals(false, probe.get("ok"));
        assertEquals("NO_KEY", probe.get("error_code"));
        assertTrue(String.valueOf(probe.get("diagnosis")).contains("未配置"));

        Map<String, Object> logs = get("/api/v1/system/ai-logs", admin, 200);
        assertFalse(((List<?>) logs.get("items")).isEmpty());
    }

    @Test
    void riskRuleCrudAndConditionSyntaxValidation() {
        String admin = login("admin", "admin123");
        Map<String, Object> created = post("/api/v1/admin/risk-rules", mapOf(
                "dimension", "task_type",
                "condition", "task_type=='讲座会务'",
                "level", "L2",
                "action", "warn_manual_review",
                "official_channel_ref", "",
                "adjust_reason", "测试规则"), admin, 200);
        long id = ((Number) created.get("id")).longValue();

        Map<String, Object> updated = put("/api/v1/admin/risk-rules/" + id, mapOf(
                "dimension", "urgency",
                "condition", "urgency=='低'",
                "level", "L1",
                "action", "auto_publish",
                "official_channel_ref", "",
                "adjust_reason", "改判测试"), admin, 200);
        assertEquals(2, ((Number) updated.get("version")).intValue());

        // 非法表达式应 400，而不是静默写入一条永不生效的规则
        assertEquals(400, postStatus("/api/v1/admin/risk-rules", mapOf(
                "dimension", "task_type",
                "condition", "task_type===",
                "level", "L2",
                "action", "warn_manual_review"), admin));

        assertEquals(200, delete("/api/v1/admin/risk-rules/" + id, admin));
    }

    // ---------------- 条件求值器 ----------------

    @Test
    void conditionEvaluatorSupportsLegacyPythonExpressions() {
        Map<String, String> env = new HashMap<>();
        env.put("task_type", "设备维修");
        env.put("urgency", "特急");
        env.put("scope", "校内");

        assertTrue(evaluator.evaluate("task_type=='设备维修'", env));
        assertTrue(evaluator.evaluate("'维修' in task_type or '搬运' in task_type", env));
        assertTrue(evaluator.evaluate("urgency=='特急' and scope=='校内'", env));
        assertFalse(evaluator.evaluate("task_type=='代办跑腿'", env));
        assertTrue(evaluator.evaluate("not (task_type=='其他')", env));
        assertTrue(evaluator.evaluate("(task_type=='设备维修' or task_type=='搬运协助') and urgency!='低'", env));
    }

    // ---------------- 增量能力：并发 / 时效 / 申诉 / 超时评价 / 导出 ----------------

    @Test
    void acceptIsAtomicAndRoleRestricted() throws Exception {
        String stu1 = login("stu01", "123456");
        String stu2 = login("stu02", "123456");
        String admin = login("admin", "admin123");
        long id = createPublished(stu1, "并发接单：求高数辅导");

        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> postStatus("/api/v1/orders/" + id + "/accept", null, stu2));
        }
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();

        int ok = 0;
        int conflict = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 200) {
                ok++;
            } else if (code == 409) {
                conflict++;
            }
        }
        assertEquals(1, ok, "并发接单只能有一个成功");
        assertEquals(7, conflict, "其余请求应返回 409");

        // 一单只结算一次信用、只留一条“接单”迁移（创建/初审的迁移不算）
        Integer ledgers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM credit_ledger WHERE order_id = ? AND event = 'accept'",
                Integer.class, id);
        assertEquals(1, ledgers);
        Integer transitions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'order_transition' AND operator = 'stu02'"
                        + " AND target = (SELECT work_order_no FROM work_orders WHERE id = ?)", Integer.class, id);
        assertEquals(1, transitions);

        // 管理员/退休账号不能接单
        long another = createPublished(stu1, "角色限制：求高数辅导");
        assertEquals(403, postStatus("/api/v1/orders/" + another + "/accept", null, admin));
        String elder = login("elder01", "123456");
        assertEquals(403, postStatus("/api/v1/orders/" + another + "/accept", null, elder));
    }

    @Test
    void plazaTimeWindowAndTimeline() {
        String stu1 = login("stu01", "123456");
        String stu2 = login("stu02", "123456");
        long id = createPublished(stu2, "时间窗口：求高数辅导");

        List<Map<String, Object>> recent = items(get("/api/v1/orders?status=published&days=1&size=100", stu1, 200));
        assertTrue(containsOrder(recent, id), "1 天内应看到新工单");

        jdbc.update("UPDATE work_orders SET created_at = ? WHERE id = ?", TimeUtil.dbDaysAgo(10), id);

        List<Map<String, Object>> windowed = items(get("/api/v1/orders?status=published&days=2&size=100", stu1, 200));
        assertFalse(containsOrder(windowed, id), "超出时间窗的历史工单不应出现在广场");

        // 不传 days 时保持旧行为（全量），避免破坏已有调用方
        List<Map<String, Object>> all = items(get("/api/v1/orders?status=published&size=100", stu1, 200));
        assertTrue(containsOrder(all, id));

        ResponseEntity<List> timelineResp = rest.exchange("/api/v1/orders/" + id + "/timeline",
                HttpMethod.GET, entity(null, stu1), List.class);
        assertEquals(200, timelineResp.getStatusCodeValue());
        List<?> timeline = timelineResp.getBody();
        assertFalse(timeline.isEmpty(), "适老端时间线至少有“已提交”");
        Map<?, ?> first = (Map<?, ?>) timeline.get(0);
        assertEquals("已提交", first.get("label"));
        assertNotNull(first.get("at"));
    }

    @Test
    void closeStaleOnlyTouchesOldPublishedAndIsIdempotent() {
        String stu2 = login("stu02", "123456");
        String admin = login("admin", "admin123");
        long id = createPublished(stu2, "超时收口：求高数辅导");
        jdbc.update("UPDATE work_orders SET created_at = ? WHERE id = ?", TimeUtil.dbDaysAgo(40), id);

        Map<String, Object> pre = get("/api/v1/admin/orders/stale-count?days=30", admin, 200);
        assertTrue(((Number) pre.get("count")).intValue() >= 1);

        Map<String, Object> first = post("/api/v1/admin/orders/close-stale?days=30", null, admin, 200);
        assertTrue(((Number) first.get("closed")).intValue() >= 1);
        assertEquals("cancelled", get("/api/v1/orders/" + id, admin, 200).get("status"));

        Map<String, Object> second = post("/api/v1/admin/orders/close-stale?days=30", null, admin, 200);
        assertEquals(0, ((Number) second.get("closed")).intValue(), "重复执行应幂等");
    }

    @Test
    void creditAppealClosesLoopAndBlocksDuplicateDecision() {
        String stu1 = login("stu01", "123456");
        String stu2 = login("stu02", "123456");
        String admin = login("admin", "admin123");

        long id = createPublished(stu1, "申诉闭环：求高数辅导");
        post("/api/v1/orders/" + id + "/accept", null, stu2, 200);
        Long ledgerId = jdbc.queryForObject(
                "SELECT id FROM credit_ledger WHERE order_id = ? AND event = 'accept' ORDER BY id DESC LIMIT 1",
                Long.class, id);
        assertNotNull(ledgerId);

        Map<String, Object> ledger = get("/api/v1/credits/" + meId(stu2) + "/ledger?size=100", stu2, 200);
        List<Map<String, Object>> rows = items(ledger);
        Map<String, Object> target = rows.stream()
                .filter(r -> ((Number) r.get("id")).longValue() == ledgerId).findFirst().orElse(null);
        assertNotNull(target);
        assertEquals(true, target.get("appealable"), "7 天内的流水应可申诉");

        post("/api/v1/credits/appeal", mapOf("ledger_id", ledgerId, "reason", "这单其实没完成"), stu2, 200);
        assertEquals(409, postStatus("/api/v1/credits/appeal",
                mapOf("ledger_id", ledgerId, "reason", "重复提交"), stu2));

        List<Map<String, Object>> appeals = items(get("/api/v1/admin/appeals?size=50", admin, 200));
        assertTrue(appeals.stream().anyMatch(a -> ((Number) a.get("ledger_id")).longValue() == ledgerId
                && "pending".equals(a.get("status"))));

        post("/api/v1/admin/appeals/" + ledgerId + "/decide",
                mapOf("decision", "reject", "opinion", "志愿者已提交完成凭证，维持原判"), admin, 200);
        assertEquals(409, postStatus("/api/v1/admin/appeals/" + ledgerId + "/decide",
                mapOf("decision", "accept", "opinion", "重复处理"), admin));

        // 没有申诉记录的流水不能被“处理”
        Long quietLedger = jdbc.queryForObject(
                "SELECT MIN(id) FROM credit_ledger WHERE id <> ?", Long.class, ledgerId);
        assertEquals(400, postStatus("/api/v1/admin/appeals/" + quietLedger + "/decide",
                mapOf("decision", "reject", "opinion", "无申诉"), admin));
    }

    @Test
    void autoRateExpiredOrderSettlesPublisherOnce() {
        String stu1 = login("stu01", "123456");
        String stu2 = login("stu02", "123456");
        String admin = login("admin", "admin123");
        long id = createPublished(stu1, "超时好评：求高数辅导");
        post("/api/v1/orders/" + id + "/accept", null, stu2, 200);
        post("/api/v1/orders/" + id + "/complete", mapOf("proof", "已讲解"), stu2, 200);
        jdbc.update("UPDATE work_orders SET updated_at = ? WHERE id = ?", TimeUtil.dbDaysAgo(10), id);

        assertTrue(orderService.autoRateExpired(7) >= 1);
        Map<String, Object> detail = get("/api/v1/orders/" + id, admin, 200);
        assertEquals("evaluated", detail.get("status"));
        Map<?, ?> rating = (Map<?, ?>) detail.get("rating");
        assertEquals(true, rating.get("auto"));

        Integer publishLedgers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM credit_ledger WHERE order_id = ? AND event = 'publish'",
                Integer.class, id);
        assertEquals(1, publishLedgers, "守约加分只结算一次");
        orderService.autoRateExpired(7);
        Integer again = jdbc.queryForObject(
                "SELECT COUNT(*) FROM credit_ledger WHERE order_id = ? AND event = 'publish'",
                Integer.class, id);
        assertEquals(1, again);
    }

    @Test
    void exportCsvHasBomAndWritesAudit() {
        String admin = login("admin", "admin123");
        String stu = login("stu01", "123456");
        // 保证库里至少两条，才能验证“超上限不截断”
        createPublished(stu, "导出抽样：求高数辅导");
        createPublished(stu, "导出抽样：帮忙带饭");
        ResponseEntity<byte[]> resp = rest.exchange("/api/v1/admin/export/orders.csv?limit=2000",
                HttpMethod.GET, entity(null, admin), byte[].class);
        assertEquals(200, resp.getStatusCodeValue());
        String csv = new String(resp.getBody(), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"), "CSV 需带 BOM，Excel 打开中文才不乱码");
        assertTrue(csv.contains("工单号"));
        Integer logs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE action = 'export_orders'", Integer.class);
        assertTrue(logs >= 1, "导出动作必须留痕");

        // 超出上限必须明确报错，不能截断后假装成功
        ResponseEntity<byte[]> tooMany = rest.exchange("/api/v1/admin/export/orders.csv?limit=1",
                HttpMethod.GET, entity(null, admin), byte[].class);
        assertEquals(400, tooMany.getStatusCodeValue());
    }

    @Test
    void riskRulePreviewIsReadOnly() {
        String admin = login("admin", "admin123");
        Integer before = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders", Integer.class);
        Map<String, Object> preview = post("/api/v1/admin/risk-rules/preview?limit=50", mapOf(
                "dimension", "task_type",
                "condition", "task_type=='学业答疑'",
                "level", "L3",
                "action", "block_and_guide"), admin, 200);
        assertTrue(((Number) preview.get("hits")).intValue() >= 1);
        assertTrue(((List<?>) preview.get("samples")).size() <= 8);
        assertNotNull(preview.get("hit_ratio"));
        Integer after = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders", Integer.class);
        assertEquals(before, after, "试跑不得改动任何工单");

        assertEquals(400, postStatus("/api/v1/admin/risk-rules/preview", mapOf(
                "dimension", "task_type", "condition", "task_type===",
                "level", "L2", "action", "warn_manual_review"), admin));
    }

    @Test
    void matchWeightRequiresReasonAndKeepsAudit() {
        String admin = login("admin", "admin123");
        assertEquals(400, putStatus("/api/v1/system/match-weights", mapOf(
                "skill", 0.4, "credit", 0.3, "completion", 0.2, "availability", 0.1), admin));

        Map<String, Object> saved = put("/api/v1/system/match-weights", mapOf(
                "skill", 0.4, "credit", 0.3, "completion", 0.2, "availability", 0.1,
                "adjust_reason", "复核 20 单后发现技能匹配比信用更重要"), admin, 200);
        assertEquals(true, saved.get("saved"));
        assertEquals(0.4, ((Number) saved.get("skill")).doubleValue(), 0.001);

        String detail = jdbc.queryForObject("SELECT detail FROM audit_logs WHERE action = 'match_weight_update'"
                + " ORDER BY id DESC LIMIT 1", String.class);
        assertTrue(detail.contains("技能匹配比信用更重要"));
        assertTrue(detail.contains("before"));
    }

    // ---------------- helpers ----------------

    private long createPublished(String token, String text) {
        Map<String, Object> created = post("/api/v1/orders", mapOf(
                "text", text, "task_type", "学业答疑", "urgency", "低"), token, 200);
        assertFalse((Boolean) created.get("blocked"));
        Map<String, Object> order = (Map<String, Object>) created.get("order");
        assertEquals("published", order.get("status"));
        return ((Number) order.get("id")).longValue();
    }

    private long meId(String token) {
        Map<String, Object> me = get("/api/v1/users/me", token, 200);
        return ((Number) me.get("id")).longValue();
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> items(Map<String, Object> body) {
        return (List<Map<String, Object>>) body.get("items");
    }

    private static boolean containsOrder(List<Map<String, Object>> items, long id) {
        return items.stream().anyMatch(o -> ((Number) o.get("id")).longValue() == id);
    }

    private String login(String username, String password) {
        Map<String, Object> body = post("/api/v1/users/login", mapOf(
                "username", username, "password", password), null, 200);
        return String.valueOf(body.get("token"));
    }

    private Map<String, Object> get(String path, String token, int expect) {
        ResponseEntity<Map> resp = rest.exchange(path, HttpMethod.GET, entity(null, token), Map.class);
        assertEquals(expect, resp.getStatusCodeValue(), "GET " + path + " -> " + resp.getBody());
        return resp.getBody();
    }

    private int getStatus(String path, String token) {
        return rest.exchange(path, HttpMethod.GET, entity(null, token), Map.class).getStatusCodeValue();
    }

    private Map<String, Object> post(String path, Object body, String token, int expect) {
        ResponseEntity<Map> resp = rest.exchange(path, HttpMethod.POST, entity(body, token), Map.class);
        assertEquals(expect, resp.getStatusCodeValue(), "POST " + path + " -> " + resp.getBody());
        return resp.getBody();
    }

    private int postStatus(String path, Object body, String token) {
        return rest.exchange(path, HttpMethod.POST, entity(body, token), Map.class).getStatusCodeValue();
    }

    private Map<String, Object> put(String path, Object body, String token, int expect) {
        ResponseEntity<Map> resp = rest.exchange(path, HttpMethod.PUT, entity(body, token), Map.class);
        assertEquals(expect, resp.getStatusCodeValue(), "PUT " + path + " -> " + resp.getBody());
        return resp.getBody();
    }

    private int putStatus(String path, Object body, String token) {
        return rest.exchange(path, HttpMethod.PUT, entity(body, token), Map.class).getStatusCodeValue();
    }

    private int delete(String path, String token) {
        return rest.exchange(path, HttpMethod.DELETE, entity(null, token), Map.class).getStatusCodeValue();
    }

    private HttpEntity<Object> entity(Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return new HttpEntity<>(body, headers);
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }
}
