package com.jnu.campus.mutual.repository;

import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.domain.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;

@Repository
public class UserRepository {

    private static final RowMapper<User> MAPPER = (rs, i) -> {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setRealName(rs.getString("real_name"));
        u.setRole(rs.getString("role"));
        u.setTenantId(rs.getString("tenant_id"));
        u.setCreditScore(rs.getInt("credit_score"));
        u.setActive(rs.getInt("is_active") != 0);
        u.setCreatedAt(rs.getString("created_at"));
        u.setUpdatedAt(rs.getString("updated_at"));
        return u;
    };

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public User findById(long id) {
        List<User> rows = jdbc.query("SELECT * FROM users WHERE id = ?", MAPPER, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public User findByUsername(String username) {
        List<User> rows = jdbc.query("SELECT * FROM users WHERE username = ?", MAPPER, username);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public long insert(String username, String passwordHash, String realName, String role, String tenantId) {
        String now = TimeUtil.nowDb();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO users(username, password_hash, real_name, role, tenant_id, credit_score,"
                            + " is_active, created_at, updated_at) VALUES(?,?,?,?,?,100,1,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, username);
            ps.setString(2, passwordHash);
            ps.setString(3, realName);
            ps.setString(4, role);
            ps.setString(5, tenantId);
            ps.setString(6, now);
            ps.setString(7, now);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public int count(String tenantId) {
        if (tenantId == null || tenantId.isEmpty()) {
            Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
            return n == null ? 0 : n;
        }
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE tenant_id = ?", Integer.class, tenantId);
        return n == null ? 0 : n;
    }

    public List<User> list(int offset, int size, String tenantId) {
        if (tenantId == null || tenantId.isEmpty()) {
            return jdbc.query("SELECT * FROM users ORDER BY id LIMIT ? OFFSET ?", MAPPER, size, offset);
        }
        return jdbc.query("SELECT * FROM users WHERE tenant_id = ? ORDER BY id LIMIT ? OFFSET ?",
                MAPPER, tenantId, size, offset);
    }

    public void update(long id, String realName, String role, Boolean active, String tenantId) {
        StringBuilder sql = new StringBuilder("UPDATE users SET updated_at = ?");
        List<Object> args = new java.util.ArrayList<>();
        args.add(TimeUtil.nowDb());
        if (realName != null) {
            sql.append(", real_name = ?");
            args.add(realName);
        }
        if (role != null) {
            sql.append(", role = ?");
            args.add(role);
        }
        if (active != null) {
            sql.append(", is_active = ?");
            args.add(active ? 1 : 0);
        }
        if (tenantId != null) {
            sql.append(", tenant_id = ?");
            args.add(tenantId);
        }
        sql.append(" WHERE id = ?");
        args.add(id);
        jdbc.update(sql.toString(), args.toArray());
    }

    public void adjustCredit(long id, int delta) {
        jdbc.update("UPDATE users SET credit_score = MAX(0, credit_score + ?), updated_at = ? WHERE id = ?",
                delta, TimeUtil.nowDb(), id);
    }

    public List<User> listCandidates(long excludeUserId) {
        return jdbc.query("SELECT * FROM users WHERE is_active = 1 AND id <> ? AND role IN ('student','senior')"
                + " ORDER BY credit_score DESC", MAPPER, excludeUserId);
    }
}
