package com.jnu.campus.mutual.common;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 当前登录用户（由 AuthInterceptor 解析 JWT 后放入 ThreadLocal）。
 */
public final class AuthContext {

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static CurrentUser get() {
        return HOLDER.get();
    }

    public static CurrentUser require() {
        CurrentUser user = HOLDER.get();
        if (user == null) {
            throw new ApiException(401, "未登录或令牌缺失");
        }
        return user;
    }

    public static void clear() {
        HOLDER.remove();
    }

    @Data
    @AllArgsConstructor
    public static class CurrentUser {
        private long id;
        private String username;
        private String role;
        private boolean excludeMine;

        public boolean isAdmin() {
            return "admin".equals(role);
        }

        /** 兼容旧版 payload 结构（AI 工具层按 Map 取值）。 */
        public Map<String, Object> asPayload() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("sub", String.valueOf(id));
            map.put("name", username);
            map.put("role", role);
            map.put("exclude_mine", excludeMine ? "true" : "false");
            return map;
        }
    }
}
