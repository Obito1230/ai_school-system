package com.jnu.campus.mutual.web;

import com.jnu.campus.mutual.common.ApiException;
import com.jnu.campus.mutual.common.AuthContext;
import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.common.TimeUtil;
import com.jnu.campus.mutual.config.AppProperties;
import com.jnu.campus.mutual.config.FrontendInfo;
import com.jnu.campus.mutual.repository.AuditRepository;
import com.jnu.campus.mutual.repository.ConfigRepository;
import com.jnu.campus.mutual.service.AiConfig;
import com.jnu.campus.mutual.service.ConfigService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 系统健康与运行信息。保留旧版 /api/health 与 /api/health/env-check 两个路径，
 * 避免已有脚本/文档失效。
 */
@RestController
public class SystemController {

    private static final String K_BRAND_NAME = "brand.name";
    private static final String K_BRAND_PHONE = "brand.phone";

    private final JdbcTemplate jdbc;
    private final AppProperties props;
    private final ConfigService configService;
    private final FrontendInfo frontendInfo;
    private final ConfigRepository configs;
    private final AuditRepository audit;

    public SystemController(JdbcTemplate jdbc, AppProperties props, ConfigService configService,
                            FrontendInfo frontendInfo, ConfigRepository configs, AuditRepository audit) {
        this.jdbc = jdbc;
        this.props = props;
        this.configService = configService;
        this.frontendInfo = frontendInfo;
        this.configs = configs;
        this.audit = audit;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        Map<String, Object> map = base();
        map.put("status", "ok");
        map.put("service", "ai-campus-mutual-aid");
        map.put("version", "1.0.0");
        return map;
    }

    @GetMapping({"/api/v1/system/health", "/api/health/deep"})
    public Map<String, Object> deepHealth() {
        Map<String, Object> map = base();
        map.put("status", "ok");
        map.put("service", "ai-campus-mutual-aid");
        map.put("version", "1.0.0");

        Map<String, Object> db = new LinkedHashMap<>();
        try {
            Integer users = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
            Integer orders = jdbc.queryForObject("SELECT COUNT(*) FROM work_orders", Integer.class);
            db.put("ok", true);
            db.put("users", users);
            db.put("orders", orders);
            db.put("file", props.dbFile().toString());
        } catch (Exception e) {
            db.put("ok", false);
            db.put("error", e.getMessage());
        }
        map.put("db", db);

        Map<String, Object> ai = new LinkedHashMap<>();
        AiConfig cfg = configService.effectiveAi();
        ai.put("configured", cfg.configured());
        ai.put("model", cfg.getModel());
        ai.put("baseUrl", cfg.getBaseUrl());
        ai.put("timeoutSeconds", cfg.getTimeoutSeconds());
        map.put("ai", ai);
        map.put("frontend", frontendInfo.info());
        return map;
    }

    /** 兼容旧版诊断端点：只证明"Key 字符串是否加载"，不能证明上游可调用（新版请用 /api/v1/system/ai-config/test）。 */
    @GetMapping("/api/health/env-check")
    public Map<String, Object> legacyEnvCheck() {
        AiConfig cfg = configService.effectiveAi();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("key_len", cfg.getApiKey().length());
        map.put("model", cfg.getModel());
        map.put("base_url", cfg.getBaseUrl());
        map.put("timeout", cfg.getTimeoutSeconds());
        map.put("env_var_set", System.getenv("AIC_GLM_API_KEY") != null);
        map.put("note", "该端点仅检查配置是否加载；真实连通性请调用 POST /api/v1/system/ai-config/test");
        return map;
    }

    /** 公开品牌信息：只返回白名单字段，供三端标题与紧急电话使用。 */
    @GetMapping("/api/v1/system/public-config")
    public Map<String, Object> publicConfig() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("brand_name", defaultValue(configs.get(K_BRAND_NAME), "济南大学"));
        map.put("campus_phone", defaultValue(configs.get(K_BRAND_PHONE), ""));
        map.put("version", "1.0.0");
        return map;
    }

    @PutMapping("/api/v1/system/brand")
    public Map<String, Object> saveBrand(@RequestBody Map<String, Object> body) {
        if (!AuthContext.require().isAdmin()) {
            throw ApiException.forbidden("仅管理员可修改品牌信息");
        }
        String name = body.get("brand_name") == null ? "" : String.valueOf(body.get("brand_name")).trim();
        String phone = body.get("campus_phone") == null ? "" : String.valueOf(body.get("campus_phone")).trim();
        if (name.length() > 40) {
            throw ApiException.badRequest("校名不能超过 40 个字符");
        }
        if (!phone.isEmpty() && !phone.matches("[0-9\\-+ ]{5,20}")) {
            throw ApiException.badRequest("电话只能包含数字、空格、+ 和 -");
        }
        configs.set(K_BRAND_NAME, name.isEmpty() ? "济南大学" : name, AuthContext.require().getUsername());
        configs.set(K_BRAND_PHONE, phone, AuthContext.require().getUsername());
        audit.write("brand_update", "brand",
                JsonUtil.write(mapOf("brand_name", name, "campus_phone", phone)),
                AuthContext.require().getUsername());
        return publicConfig();
    }

    private static String defaultValue(String v, String fallback) {
        return v == null || v.trim().isEmpty() ? fallback : v;
    }

    private static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    private Map<String, Object> base() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("timestamp", TimeUtil.nowIso());
        map.put("runtime", "Java " + System.getProperty("java.version") + " / Spring Boot 2.7");
        return map;
    }
}
