package com.jnu.campus.mutual.repository;

import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.CreditRule;
import com.jnu.campus.mutual.domain.RiskRule;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class RuleRepository {

    private static final RowMapper<RiskRule> RISK_MAPPER = (rs, i) -> {
        RiskRule r = new RiskRule();
        r.setId(rs.getLong("id"));
        r.setDimension(rs.getString("dimension"));
        r.setCondition(rs.getString("condition"));
        r.setLevel(rs.getString("level"));
        r.setAction(rs.getString("action"));
        r.setOfficialChannelRef(rs.getString("official_channel_ref"));
        r.setVersion(rs.getInt("version"));
        r.setUpdatedBy(rs.getString("updated_by"));
        r.setAdjustReason(rs.getString("adjust_reason"));
        r.setCreatedAt(rs.getString("created_at"));
        r.setUpdatedAt(rs.getString("updated_at"));
        return r;
    };

    private static final RowMapper<CreditRule> CREDIT_MAPPER = (rs, i) -> {
        CreditRule r = new CreditRule();
        r.setId(rs.getLong("id"));
        r.setRuleCode(rs.getString("rule_code"));
        r.setEvent(rs.getString("event"));
        r.setCondition(rs.getString("condition"));
        r.setDelta(rs.getInt("delta"));
        r.setEnabled(rs.getInt("enabled") != 0);
        r.setVersion(rs.getInt("version"));
        r.setUpdatedBy(rs.getString("updated_by"));
        r.setCreatedAt(rs.getString("created_at"));
        r.setUpdatedAt(rs.getString("updated_at"));
        return r;
    };

    private final JdbcTemplate jdbc;

    public RuleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------- 风险规则 ----------------

    public List<RiskRule> riskRules() {
        return jdbc.query("SELECT * FROM risk_rules ORDER BY id", RISK_MAPPER);
    }

    public RiskRule riskRule(long id) {
        List<RiskRule> rows = jdbc.query("SELECT * FROM risk_rules WHERE id = ?", RISK_MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public long insertRiskRule(RiskRule r) {
        String now = TimeUtil.nowDb();
        jdbc.update("INSERT INTO risk_rules(dimension, condition, level, action, official_channel_ref,"
                        + " version, updated_by, adjust_reason, created_at, updated_at) VALUES(?,?,?,?,?,1,?,?,?,?)",
                r.getDimension(), r.getCondition(), r.getLevel(), r.getAction(),
                nvl(r.getOfficialChannelRef()), nvl(r.getUpdatedBy()), nvl(r.getAdjustReason()), now, now);
        Long id = jdbc.queryForObject("SELECT last_insert_rowid()", Long.class);
        return id == null ? 0 : id;
    }

    public void updateRiskRule(long id, RiskRule r) {
        jdbc.update("UPDATE risk_rules SET dimension = ?, condition = ?, level = ?, action = ?,"
                        + " official_channel_ref = ?, adjust_reason = ?, version = version + 1, updated_by = ?,"
                        + " updated_at = ? WHERE id = ?",
                r.getDimension(), r.getCondition(), r.getLevel(), r.getAction(),
                nvl(r.getOfficialChannelRef()), nvl(r.getAdjustReason()), nvl(r.getUpdatedBy()),
                TimeUtil.nowDb(), id);
    }

    public void deleteRiskRule(long id) {
        jdbc.update("DELETE FROM risk_rules WHERE id = ?", id);
    }

    public int riskRuleVersion(long id) {
        Integer v = jdbc.queryForObject("SELECT version FROM risk_rules WHERE id = ?", Integer.class, id);
        return v == null ? 0 : v;
    }

    // ---------------- 积分规则 ----------------

    public List<CreditRule> creditRules() {
        return jdbc.query("SELECT * FROM credit_rules ORDER BY id", CREDIT_MAPPER);
    }

    public CreditRule creditRule(long id) {
        List<CreditRule> rows = jdbc.query("SELECT * FROM credit_rules WHERE id = ?", CREDIT_MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public CreditRule findByCode(String code) {
        List<CreditRule> rows = jdbc.query("SELECT * FROM credit_rules WHERE rule_code = ?", CREDIT_MAPPER, code);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 取该事件下启用且最新的一条规则（留痕 rule_id / rule_version）。 */
    public CreditRule latestEnabledForEvent(String event) {
        List<CreditRule> rows = jdbc.query("SELECT * FROM credit_rules WHERE event = ? AND enabled = 1"
                + " ORDER BY id DESC LIMIT 1", CREDIT_MAPPER, event);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public long insertCreditRule(CreditRule r) {
        String now = TimeUtil.nowDb();
        jdbc.update("INSERT INTO credit_rules(rule_code, event, condition, delta, enabled, version, updated_by,"
                        + " created_at, updated_at) VALUES(?,?,?,?,?,1,?,?,?)",
                r.getRuleCode(), r.getEvent(), nvl(r.getCondition()), r.getDelta(), r.isEnabled() ? 1 : 0,
                nvl(r.getUpdatedBy()), now, now);
        Long id = jdbc.queryForObject("SELECT last_insert_rowid()", Long.class);
        return id == null ? 0 : id;
    }

    public void updateCreditRule(long id, CreditRule r) {
        jdbc.update("UPDATE credit_rules SET rule_code = ?, event = ?, condition = ?, delta = ?, enabled = ?,"
                        + " version = version + 1, updated_by = ?, updated_at = ? WHERE id = ?",
                r.getRuleCode(), r.getEvent(), nvl(r.getCondition()), r.getDelta(), r.isEnabled() ? 1 : 0,
                nvl(r.getUpdatedBy()), TimeUtil.nowDb(), id);
    }

    public void deleteCreditRule(long id) {
        jdbc.update("DELETE FROM credit_rules WHERE id = ?", id);
    }

    public int creditRuleVersion(long id) {
        Integer v = jdbc.queryForObject("SELECT version FROM credit_rules WHERE id = ?", Integer.class, id);
        return v == null ? 0 : v;
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }
}
