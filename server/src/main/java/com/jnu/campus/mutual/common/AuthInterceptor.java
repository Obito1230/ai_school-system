package com.jnu.campus.mutual.common;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 鉴权拦截器：Bearer JWT → AuthContext；管理端路径额外校验 admin 角色。
 *
 * <p>旧版用 FastAPI 依赖注入做鉴权，重构后集中到一处，避免漏加 Depends 导致接口裸奔。</p>
 */
public class AuthInterceptor implements HandlerInterceptor {

    private static final Set<String> PUBLIC_PATHS = new HashSet<>(Arrays.asList(
            "/api/health",
            "/api/v1/system/health",
            "/api/v1/system/public-config",
            "/api/v1/users",
            "/api/v1/users/login"
    ));

    private final JwtService jwtService;

    public AuthInterceptor(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (PUBLIC_PATHS.contains(path)) {
            return true;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new ApiException(401, "未登录或令牌缺失");
        }
        JsonNode payload = jwtService.decode(header.substring(7).trim());
        if (payload == null) {
            throw new ApiException(401, "令牌无效或已过期");
        }

        AuthContext.CurrentUser user = new AuthContext.CurrentUser(
                payload.path("sub").asLong(0),
                payload.path("name").asText(""),
                payload.path("role").asText("student"),
                !"false".equalsIgnoreCase(payload.path("exclude_mine").asText("true"))
        );
        if (user.getId() <= 0) {
            throw new ApiException(401, "令牌无效或已过期");
        }

        boolean adminOnly = path.startsWith("/api/v1/admin/")
                || path.startsWith("/api/v1/system/");
        if (adminOnly && !user.isAdmin()) {
            throw new ApiException(403, "需要管理员权限");
        }
        AuthContext.set(user);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        AuthContext.clear();
    }
}
