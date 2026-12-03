package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.common.JwtService;
import com.jnu.campus.mutual.common.PasswordUtil;
import com.jnu.campus.mutual.domain.User;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.UserRepository;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账号服务：登录 / 注册 / 当前用户。
 *
 * <p>安全修正：公开注册只允许 student/senior，旧版允许直接注册 admin。</p>
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final AuditRepository audit;
    private final JwtService jwt;

    public AuthService(UserRepository users, AuditRepository audit, JwtService jwt) {
        this.users = users;
        this.audit = audit;
        this.jwt = jwt;
    }

    public Map<String, Object> login(String username, String password) {
        User u = users.findByUsername(username == null ? "" : username.trim());
        if (u == null || !PasswordUtil.verify(password, u.getPasswordHash())) {
            audit.write("login_failed", username, JsonUtil.write(mapOf("reason", "用户名或密码错误")),
                    username == null ? "" : username);
            throw new ApiException(401, "用户名或密码错误");
        }
        if (!u.isActive()) {
            audit.write("login_failed", username, JsonUtil.write(mapOf("reason", "账号已禁用")), username);
            throw new ApiException(403, "账号已被禁用，请联系管理员");
        }
        audit.write("login", u.getUsername(), JsonUtil.write(mapOf("role", u.getRole())), u.getUsername());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", jwt.create(u.getId(), u.getUsername(), u.getRole()));
        out.put("user", userMap(u, true));
        return out;
    }

    public Map<String, Object> register(RegisterIn in) {
        if (in.getUsername() == null || in.getUsername().trim().isEmpty()) {
            throw ApiException.badRequest("用户名不能为空");
        }
        if (in.getPassword() == null || in.getPassword().length() < 6) {
            throw ApiException.badRequest("密码至少 6 位");
        }
        String role = in.getRole() == null || in.getRole().isEmpty() ? "student" : in.getRole();
        if (!"student".equals(role) && !"senior".equals(role)) {
            throw ApiException.badRequest("公开注册仅支持 student/senior 角色");
        }
        if (users.findByUsername(in.getUsername().trim()) != null) {
            throw ApiException.badRequest("用户名已存在");
        }
        long id = users.insert(in.getUsername().trim(), PasswordUtil.hash(in.getPassword()),
                in.getRealName() == null ? "" : in.getRealName(), role,
                in.getTenantId() == null || in.getTenantId().isEmpty() ? "default" : in.getTenantId());
        User u = users.findById(id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", u.getId());
        out.put("username", u.getUsername());
        out.put("role", u.getRole());
        out.put("tenant_id", u.getTenantId());
        return out;
    }

    public Map<String, Object> me(AuthContext.CurrentUser current) {
        User u = users.findById(current.getId());
        if (u == null) {
            throw ApiException.notFound("用户不存在");
        }
        return userMap(u, true);
    }

    public Map<String, Object> userMap(User u, boolean withCredit) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("real_name", u.getRealName());
        m.put("role", u.getRole());
        m.put("tenant_id", u.getTenantId());
        if (withCredit) {
            m.put("credit_score", u.getCreditScore());
        }
        m.put("is_active", u.isActive());
        return m;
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
    public static class LoginIn {
        private String username;
        private String password;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class RegisterIn {
        private String username;
        private String password;
        private String realName = "";
        private String role = "student";
        private String tenantId = "default";
    }
}
