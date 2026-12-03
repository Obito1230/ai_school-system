package com.jnu.campus.mutual.repository;

import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.AuditLog;
import com.jnu.campus.mutual.domain.CreditLedger;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;

@Repository
public class AuditRepository {

    private static final RowMapper<AuditLog> MAPPER = (rs, i) -> {
        AuditLog a = new AuditLog();
        a.setId(rs.getLong("id"));
        a.setAction(rs.getString("action"));
        a.setTarget(rs.getString("target"));
        a.setDetailJson(rs.getString("detail"));
        a.setOperator(rs.getString("operator"));
        a.setCreatedAt(rs.getString("created_at"));
        return a;
    };

    private final JdbcTemplate jdbc;

    public AuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void write(String action, String target, String detailJson, String operator) {
        String now = TimeUtil.nowDb();
        jdbc.update("INSERT INTO audit_logs(action, target, detail, operator, created_at, updated_at)"
                        + " VALUES(?,?,?,?,?,?)",
                action, nvl(target), detailJson,
                operator == null || operator.isEmpty() ? "system" : operator, now, now);
    }

    public List<AuditLog> list(String action, int offset, int size) {
        if (action == null || action.isEmpty()) {
            return jdbc.query("SELECT * FROM audit_logs ORDER BY id DESC LIMIT ? OFFSET ?",
                    MAPPER, size, offset);
        }
        return jdbc.query("SELECT * FROM audit_logs WHERE action = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                MAPPER, action, size, offset);
    }

    public int count(String action) {
        Integer n;
        if (action == null || action.isEmpty()) {
            n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs", Integer.class);
        } else {
            n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = ?", Integer.class, action);
        }
        return n == null ? 0 : n;
    }

    /** 某对象的全部审计记录（工单时间线用），按时间正序。 */
    public List<AuditLog> listByTarget(String target) {
        return jdbc.query("SELECT * FROM audit_logs WHERE target = ? ORDER BY id ASC", MAPPER, target);
    }

    /** 信用申诉：按流水倒序分页。 */
    public List<AuditLog> appeals(int offset, int size) {
        return jdbc.query("SELECT * FROM audit_logs WHERE action = 'credit_appeal'"
                + " ORDER BY id DESC LIMIT ? OFFSET ?", MAPPER, size, offset);
    }

    public int appealCount() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'credit_appeal'",
                Integer.class);
        return n == null ? 0 : n;
    }

    /** 某条申诉流水的最新处理结论。 */
    public AuditLog latestDecision(String target) {
        List<AuditLog> rows = jdbc.query("SELECT * FROM audit_logs WHERE action = 'credit_appeal_decision'"
                + " AND target = ? ORDER BY id DESC LIMIT 1", MAPPER, target);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public boolean existsAppeal(String target) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs"
                + " WHERE action = 'credit_appeal' AND target = ?", Integer.class, target);
        return n != null && n > 0;
    }

    // ---------------- 积分流水 ----------------

    private static final RowMapper<CreditLedger> LEDGER_MAPPER = (rs, i) -> {
        CreditLedger l = new CreditLedger();
        l.setId(rs.getLong("id"));
        l.setUserId(rs.getLong("user_id"));
        long orderId = rs.getLong("order_id");
        l.setOrderId(rs.wasNull() ? null : orderId);
        l.setEvent(rs.getString("event"));
        long ruleId = rs.getLong("rule_id");
        l.setRuleId(rs.wasNull() ? null : ruleId);
        int ruleVersion = rs.getInt("rule_version");
        l.setRuleVersion(rs.wasNull() ? null : ruleVersion);
        l.setDelta(rs.getInt("delta"));
        l.setRemark(rs.getString("remark"));
        l.setOperator(rs.getString("operator"));
        l.setCreatedAt(rs.getString("created_at"));
        return l;
    };

    public void writeLedger(long userId, Long orderId, String event, Long ruleId, Integer ruleVersion,
                            int delta, String remark, String operator) {
        String now = TimeUtil.nowDb();
        jdbc.update("INSERT INTO credit_ledger(user_id, order_id, event, rule_id, rule_version, delta,"
                        + " remark, operator, created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?)",
                userId, orderId, event, ruleId, ruleVersion, delta, nvl(remark), nvl(operator), now, now);
    }

    public List<CreditLedger> ledgerByUser(long userId, int offset, int size) {
        return jdbc.query("SELECT * FROM credit_ledger WHERE user_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                LEDGER_MAPPER, userId, size, offset);
    }

    public CreditLedger ledgerById(long id) {
        List<CreditLedger> rows = jdbc.query("SELECT * FROM credit_ledger WHERE id = ?", LEDGER_MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int ledgerCountByUser(long userId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM credit_ledger WHERE user_id = ?",
                Integer.class, userId);
        return n == null ? 0 : n;
    }

    public List<CreditLedger> ledgerAll(Long userId, int offset, int size) {
        if (userId == null) {
            return jdbc.query("SELECT * FROM credit_ledger ORDER BY id DESC LIMIT ? OFFSET ?",
                    LEDGER_MAPPER, size, offset);
        }
        return jdbc.query("SELECT * FROM credit_ledger WHERE user_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                LEDGER_MAPPER, userId, size, offset);
    }

    public int ledgerCount(Long userId) {
        Integer n;
        if (userId == null) {
            n = jdbc.queryForObject("SELECT COUNT(*) FROM credit_ledger", Integer.class);
        } else {
            n = jdbc.queryForObject("SELECT COUNT(*) FROM credit_ledger WHERE user_id = ?",
                    Integer.class, userId);
        }
        return n == null ? 0 : n;
    }

    public void writeAiLog(String scene, boolean ok, Integer httpStatus, long latencyMs, String model,
                           String errorCode, String errorMessage, String operator) {
        String now = TimeUtil.nowDb();
        jdbc.update("INSERT INTO ai_call_logs(scene, ok, http_status, latency_ms, model, error_code,"
                        + " error_message, operator, created_at) VALUES(?,?,?,?,?,?,?,?,?)",
                scene, ok ? 1 : 0, httpStatus, latencyMs, nvl(model), nvl(errorCode),
                truncate(nvl(errorMessage), 500), nvl(operator), now);
    }

    public List<java.util.Map<String, Object>> aiLogs(int limit) {
        List<java.util.Map<String, Object>> list = new ArrayList<>();
        jdbc.query("SELECT * FROM ai_call_logs ORDER BY id DESC LIMIT ?", rs -> {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", rs.getLong("id"));
            m.put("scene", rs.getString("scene"));
            m.put("ok", rs.getInt("ok") != 0);
            m.put("http_status", (Integer) rs.getObject("http_status"));
            m.put("latency_ms", rs.getLong("latency_ms"));
            m.put("model", rs.getString("model"));
            m.put("error_code", rs.getString("error_code"));
            m.put("error_message", rs.getString("error_message"));
            m.put("operator", rs.getString("operator"));
            m.put("created_at", TimeUtil.toIso(rs.getString("created_at")));
            list.add(m);
        }, limit);
        return list;
    }

    /** 近 N 小时 AI 调用健康度。 */
    public java.util.Map<String, Object> aiStats(int hours) {
        final String from = java.time.LocalDateTime.now().minusHours(Math.max(1, hours))
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        java.util.Map<String, Object> stats = new java.util.LinkedHashMap<>();
        jdbc.query("SELECT COUNT(*) total, SUM(CASE WHEN ok = 1 THEN 1 ELSE 0 END) ok_count,"
                        + " AVG(latency_ms) avg_latency FROM ai_call_logs WHERE created_at >= ?",
                rs -> {
                    stats.put("total", rs.getInt("total"));
                    stats.put("ok", rs.getInt("ok_count"));
                    stats.put("avg_latency_ms", Math.round(rs.getDouble("avg_latency")));
                }, from);
        final java.util.Map<String, Object> scenes = new java.util.LinkedHashMap<>();
        stats.put("scenes", scenes);
        jdbc.query("SELECT scene, COUNT(*) c, SUM(CASE WHEN ok = 1 THEN 1 ELSE 0 END) ok_count"
                + " FROM ai_call_logs WHERE created_at >= ? GROUP BY scene", rs -> {
            java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("total", rs.getInt("c"));
            item.put("ok", rs.getInt("ok_count"));
            scenes.put(rs.getString("scene"), item);
        }, from);
        return stats;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
