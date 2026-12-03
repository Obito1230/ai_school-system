package com.jnu.campus.mutual.repository;

import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.WorkOrder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工单 DAO。所有筛选条件（状态/风险/关键字/租户）都下推到 SQL，
 * 不再像旧版那样把全表捞进内存再过滤。
 */
@Repository
public class OrderRepository {

    private static final RowMapper<WorkOrder> MAPPER = (rs, i) -> {
        WorkOrder o = new WorkOrder();
        o.setId(rs.getLong("id"));
        o.setWorkOrderNo(rs.getString("work_order_no"));
        o.setTenantId(rs.getString("tenant_id"));
        o.setRequesterId(rs.getLong("requester_id"));
        o.setTitle(rs.getString("title"));
        o.setTranscript(rs.getString("transcript"));
        o.setAsrConfidence(rs.getDouble("asr_confidence"));
        o.setTaskType(rs.getString("task_type"));
        o.setUrgency(rs.getString("urgency"));
        o.setLocation(rs.getString("location"));
        o.setTimeSlot(rs.getString("time_slot"));
        o.setDescription(rs.getString("description"));
        o.setParseConfidence(rs.getDouble("parse_confidence"));
        o.setRiskLevel(rs.getString("risk_level"));
        o.setRiskConfidence(rs.getDouble("risk_confidence"));
        o.setStatus(rs.getString("status"));
        o.setOfficial(rs.getInt("is_official") != 0);
        o.setBlockedReason(rs.getString("blocked_reason"));
        o.setBlockedAt(rs.getString("blocked_at"));
        o.setBlockedBy(rs.getString("blocked_by"));
        o.setOfficialChannelRef(rs.getString("official_channel_ref"));
        o.setReviewRecordJson(rs.getString("review_record"));
        long volunteerId = rs.getLong("volunteer_id");
        o.setVolunteerId(rs.wasNull() ? null : volunteerId);
        o.setCompletionProof(rs.getString("completion_proof"));
        o.setRatingJson(rs.getString("rating"));
        o.setCreatedAt(rs.getString("created_at"));
        o.setUpdatedAt(rs.getString("updated_at"));
        return o;
    };

    private final JdbcTemplate jdbc;

    public OrderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(WorkOrder o) {
        String now = TimeUtil.nowDb();
        o.setCreatedAt(now);
        o.setUpdatedAt(now);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO work_orders(work_order_no, tenant_id, requester_id, title, transcript,"
                            + " asr_confidence, task_type, urgency, location, time_slot, description,"
                            + " parse_confidence, risk_level, risk_confidence, status, is_official,"
                            + " blocked_reason, blocked_at, blocked_by, official_channel_ref, review_record,"
                            + " volunteer_id, completion_proof, rating, created_at, updated_at)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, o.getWorkOrderNo());
            ps.setString(2, o.getTenantId());
            ps.setLong(3, o.getRequesterId());
            ps.setString(4, o.getTitle());
            ps.setString(5, o.getTranscript());
            ps.setDouble(6, o.getAsrConfidence());
            ps.setString(7, o.getTaskType());
            ps.setString(8, o.getUrgency());
            ps.setString(9, o.getLocation());
            ps.setString(10, o.getTimeSlot());
            ps.setString(11, o.getDescription());
            ps.setDouble(12, o.getParseConfidence());
            ps.setString(13, o.getRiskLevel());
            ps.setDouble(14, o.getRiskConfidence());
            ps.setString(15, o.getStatus());
            ps.setInt(16, o.isOfficial() ? 1 : 0);
            ps.setString(17, nvl(o.getBlockedReason()));
            ps.setString(18, o.getBlockedAt());
            ps.setString(19, nvl(o.getBlockedBy()));
            ps.setString(20, nvl(o.getOfficialChannelRef()));
            ps.setString(21, o.getReviewRecordJson());
            if (o.getVolunteerId() == null) {
                ps.setNull(22, java.sql.Types.INTEGER);
            } else {
                ps.setLong(22, o.getVolunteerId());
            }
            ps.setString(23, nvl(o.getCompletionProof()));
            ps.setString(24, o.getRatingJson());
            ps.setString(25, now);
            ps.setString(26, now);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public WorkOrder findById(long id) {
        List<WorkOrder> rows = jdbc.query("SELECT * FROM work_orders WHERE id = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public WorkOrder findByNo(String no) {
        List<WorkOrder> rows = jdbc.query("SELECT * FROM work_orders WHERE work_order_no = ?", MAPPER, no);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void updateStatus(long id, String status) {
        jdbc.update("UPDATE work_orders SET status = ?, updated_at = ? WHERE id = ?",
                status, TimeUtil.nowDb(), id);
    }

    public void updateConfirmed(long id, String title, String taskType, String urgency, String location,
                                String timeSlot, String description, String riskLevel, double riskConfidence) {
        jdbc.update("UPDATE work_orders SET title = ?, task_type = ?, urgency = ?, location = ?, time_slot = ?,"
                        + " description = ?, risk_level = ?, risk_confidence = ?, updated_at = ? WHERE id = ?",
                title, taskType, urgency, location, timeSlot, description, riskLevel, riskConfidence,
                TimeUtil.nowDb(), id);
    }

    public void markBlocked(long id, String reason, String by, String channel) {
        jdbc.update("UPDATE work_orders SET blocked_reason = ?, blocked_at = ?, blocked_by = ?,"
                        + " official_channel_ref = ?, updated_at = ? WHERE id = ?",
                reason, TimeUtil.nowDb(), by, nvl(channel), TimeUtil.nowDb(), id);
    }

    public void setVolunteer(long id, long volunteerId) {
        jdbc.update("UPDATE work_orders SET volunteer_id = ?, updated_at = ? WHERE id = ?",
                volunteerId, TimeUtil.nowDb(), id);
    }

    /**
     * 原子接单：只有仍处于 published 且没有承接人的工单才会被更新。
     * 返回受影响行数，调用方据此判断是否抢单失败（并发安全的关键）。
     */
    public int acceptIfAvailable(long id, long volunteerId) {
        String now = TimeUtil.nowDb();
        return jdbc.update("UPDATE work_orders SET volunteer_id = ?, status = ?, updated_at = ?"
                        + " WHERE id = ? AND status = ? AND volunteer_id IS NULL",
                volunteerId, "accepted", now, id, "published");
    }

    /** 带前置状态的状态迁移，返回 0 表示状态已被别人改走。 */
    public int updateStatusIf(long id, String to, String from) {
        return jdbc.update("UPDATE work_orders SET status = ?, updated_at = ? WHERE id = ? AND status = ?",
                to, TimeUtil.nowDb(), id, from);
    }

    public void setCompletionProof(long id, String proof) {
        jdbc.update("UPDATE work_orders SET completion_proof = ?, updated_at = ? WHERE id = ?",
                proof, TimeUtil.nowDb(), id);
    }

    public void setRating(long id, String ratingJson) {
        jdbc.update("UPDATE work_orders SET rating = ?, updated_at = ? WHERE id = ?",
                ratingJson, TimeUtil.nowDb(), id);
    }

    public void setReviewRecord(long id, String reviewJson) {
        jdbc.update("UPDATE work_orders SET review_record = ?, updated_at = ? WHERE id = ?",
                reviewJson, TimeUtil.nowDb(), id);
    }

    public void updateRiskLevel(long id, String level) {
        jdbc.update("UPDATE work_orders SET risk_level = ?, updated_at = ? WHERE id = ?",
                level, TimeUtil.nowDb(), id);
    }

    // ---------------- 查询 ----------------

    public List<WorkOrder> plaza(String status, String keyword, Long excludeRequesterId,
                                 Integer days, int offset, int size) {
        SqlParts parts = plazaWhere(status, keyword, excludeRequesterId, days);
        parts.sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        parts.args.add(size);
        parts.args.add(offset);
        return jdbc.query("SELECT * FROM work_orders" + parts.sql, MAPPER, parts.args.toArray());
    }

    public int plazaCount(String status, String keyword, Long excludeRequesterId, Integer days) {
        SqlParts parts = plazaWhere(status, keyword, excludeRequesterId, days);
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders" + parts.sql, Integer.class,
                parts.args.toArray());
        return n == null ? 0 : n;
    }

    private SqlParts plazaWhere(String status, String keyword, Long excludeRequesterId, Integer days) {
        SqlParts p = new SqlParts();
        if (status != null && !status.isEmpty()) {
            p.sql.append(" WHERE status = ?");
            p.args.add(status);
        } else {
            p.sql.append(" WHERE status IN ('published','matching')");
        }
        if (days != null && days > 0) {
            p.sql.append(" AND created_at >= ?");
            p.args.add(TimeUtil.dbDaysAgo(days));
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String like = "%" + keyword.trim() + "%";
            p.sql.append(" AND (title LIKE ? OR description LIKE ? OR location LIKE ?)");
            p.args.add(like);
            p.args.add(like);
            p.args.add(like);
        }
        if (excludeRequesterId != null) {
            p.sql.append(" AND requester_id <> ?");
            p.args.add(excludeRequesterId);
        }
        return p;
    }

    public List<WorkOrder> mine(long userId, int offset, int size) {
        return jdbc.query("SELECT * FROM work_orders WHERE requester_id = ? OR volunteer_id = ?"
                        + " ORDER BY id DESC LIMIT ? OFFSET ?",
                MAPPER, userId, userId, size, offset);
    }

    public int mineCount(long userId) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders WHERE requester_id = ? OR volunteer_id = ?",
                Integer.class, userId, userId);
        return n == null ? 0 : n;
    }

    public List<WorkOrder> adminList(String status, String riskLevel, String keyword, Boolean official,
                                     int offset, int size) {
        SqlParts p = adminWhere(status, riskLevel, keyword, official);
        p.sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        p.args.add(size);
        p.args.add(offset);
        return jdbc.query("SELECT * FROM work_orders" + p.sql, MAPPER, p.args.toArray());
    }

    public int adminCount(String status, String riskLevel, String keyword, Boolean official) {
        SqlParts p = adminWhere(status, riskLevel, keyword, official);
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders" + p.sql, Integer.class,
                p.args.toArray());
        return n == null ? 0 : n;
    }

    private SqlParts adminWhere(String status, String riskLevel, String keyword, Boolean official) {
        SqlParts p = new SqlParts();
        p.sql.append(" WHERE 1=1");
        if (status != null && !status.isEmpty()) {
            p.sql.append(" AND status = ?");
            p.args.add(status);
        }
        if (riskLevel != null && !riskLevel.isEmpty()) {
            p.sql.append(" AND risk_level = ?");
            p.args.add(riskLevel);
        }
        if (official != null) {
            p.sql.append(" AND is_official = ?");
            p.args.add(official ? 1 : 0);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String like = "%" + keyword.trim() + "%";
            p.sql.append(" AND (title LIKE ? OR description LIKE ? OR location LIKE ? OR work_order_no LIKE ?)");
            p.args.add(like);
            p.args.add(like);
            p.args.add(like);
            p.args.add(like);
        }
        return p;
    }

    public List<WorkOrder> reviewQueue() {
        return jdbc.query("SELECT * FROM work_orders WHERE status = 'pending_manual_review' ORDER BY id",
                MAPPER);
    }

    public List<WorkOrder> officialTasks() {
        return jdbc.query("SELECT * FROM work_orders WHERE is_official = 1 ORDER BY id DESC", MAPPER);
    }

    public Map<String, Integer> countByStatus() {
        Map<String, Integer> map = new LinkedHashMap<>();
        jdbc.query("SELECT status, COUNT(*) c FROM work_orders GROUP BY status",
                rs -> {
                    map.put(rs.getString("status"), rs.getInt("c"));
                });
        return map;
    }

    public Map<String, Integer> countByRiskLevel() {
        Map<String, Integer> map = new LinkedHashMap<>();
        jdbc.query("SELECT risk_level, COUNT(*) c FROM work_orders WHERE risk_level <> '' GROUP BY risk_level",
                rs -> {
                    map.put(rs.getString("risk_level"), rs.getInt("c"));
                });
        return map;
    }

    public int countAll() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders", Integer.class);
        return n == null ? 0 : n;
    }

    public int countOfficial() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders WHERE is_official = 1", Integer.class);
        return n == null ? 0 : n;
    }

    public int countBlockedByLevel(String level) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM work_orders WHERE status = 'blocked' AND risk_level = ?",
                Integer.class, level);
        return n == null ? 0 : n;
    }

    /** 已有复核记录的工单，用于统计平均复核时长。 */
    public List<WorkOrder> recentReviewed(int limit) {
        return jdbc.query("SELECT * FROM work_orders WHERE review_record <> ''"
                + " ORDER BY id DESC LIMIT ?", MAPPER, limit);
    }

    public double pendingOldestHours() {
        Double h = jdbc.queryForObject("SELECT (julianday('now','localtime') - julianday(MIN(created_at))) * 24"
                + " FROM work_orders WHERE status = 'pending_manual_review'", Double.class);
        return h == null ? 0 : Math.max(0, h);
    }

    /** 近 N 天按日期聚合的创建/拦截数量。 */
    public Map<String, int[]> trendSince(String startDate) {
        Map<String, int[]> map = new LinkedHashMap<>();
        jdbc.query("SELECT substr(created_at,1,10) d, COUNT(*) c,"
                        + " SUM(CASE WHEN status = 'blocked' THEN 1 ELSE 0 END) b"
                        + " FROM work_orders WHERE substr(created_at,1,10) >= ? GROUP BY d",
                rs -> {
                    map.put(rs.getString("d"), new int[]{rs.getInt("c"), rs.getInt("b")});
                }, startDate);
        return map;
    }

    /** 某个志愿者承接过的工单数（按状态集合过滤），用于匹配打分。 */
    public int countByVolunteer(long volunteerId, List<String> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return 0;
        }
        StringBuilder in = new StringBuilder();
        List<Object> args = new ArrayList<>();
        args.add(volunteerId);
        for (String s : statuses) {
            in.append(in.length() == 0 ? "?" : ",?");
            args.add(s);
        }
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders WHERE volunteer_id = ?"
                + " AND status IN (" + in + ")", Integer.class, args.toArray());
        return n == null ? 0 : n;
    }

    /** 某志愿者在指定任务类型上的完成数（技能匹配依据）。 */
    public int countByVolunteerAndType(long volunteerId, String taskType, List<String> statuses) {
        StringBuilder in = new StringBuilder();
        List<Object> args = new ArrayList<>();
        args.add(volunteerId);
        args.add(taskType);
        for (String s : statuses) {
            in.append(in.length() == 0 ? "?" : ",?");
            args.add(s);
        }
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders WHERE volunteer_id = ?"
                + " AND task_type = ? AND status IN (" + in + ")", Integer.class, args.toArray());
        return n == null ? 0 : n;
    }

    /** 超过 N 天仍无人接单的工单；只取 id/单号，用于批量收口。 */
    public List<WorkOrder> stalePublished(int days, int limit) {
        return jdbc.query("SELECT * FROM work_orders WHERE status = 'published' AND created_at < ?"
                        + " ORDER BY id ASC LIMIT ?",
                MAPPER, TimeUtil.dbDaysAgo(days), limit);
    }

    public int countStalePublished(int days) {
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM work_orders WHERE status = 'published' AND created_at < ?",
                Integer.class, TimeUtil.dbDaysAgo(days));
        return n == null ? 0 : n;
    }

    /** 已完成超过 N 天仍未评价的工单，用于超时默认好评。 */
    public List<WorkOrder> completedBefore(int days) {
        return jdbc.query("SELECT * FROM work_orders WHERE status = 'completed' AND updated_at < ?"
                + " ORDER BY id ASC LIMIT 200", MAPPER, TimeUtil.dbDaysAgo(days));
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static class SqlParts {
        private final StringBuilder sql = new StringBuilder();
        private final List<Object> args = new ArrayList<>();
    }
}
