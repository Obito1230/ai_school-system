package com.jnu.campus.mutual.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 应用配置。数据库与上传目录默认落在项目内，避免占用 C 盘。
 * 优先读取环境变量 / .env，其次使用默认值。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** SQLite 文件路径（默认 项目根/data/app.db） */
    private String dbPath = defaultDbPath();

    /** 上传目录 */
    private String uploadDir = Paths.get(root(), "data", "uploads").toString();

    private Jwt jwt = new Jwt();
    private Ai ai = new Ai();
    private Admin admin = new Admin();

    @Data
    public static class Jwt {
        private String secret = env("AIC_SECRET_KEY", "demo-secret-key-change-me");
        private int expireHours = intEnv("AIC_TOKEN_EXPIRE_HOURS", 12);
    }

    @Data
    public static class Ai {
        private String apiKey = env("AIC_GLM_API_KEY", "");
        private String baseUrl = env("AIC_GLM_BASE_URL", "https://open.bigmodel.cn/api/paas/v4");
        private String model = env("AIC_GLM_MODEL", "glm-4-flash");
        private String vlModel = env("AIC_GLM_VL_MODEL", "glm-4v-flash");
        /** 旧版默认 10s，实测首字延迟可达 3~8s，过短会频繁"静默降级"；这里提到 20s */
        private int timeoutSeconds = intEnv("AIC_GLM_TIMEOUT", 20);
        /** 可选 HTTP 代理，如 http://127.0.0.1:7890（Java 默认不读系统代理环境变量） */
        private String proxy = env("AIC_GLM_PROXY", "");
        /** 失败重试次数（仅针对超时/5xx 等瞬时错误） */
        private int maxRetries = intEnv("AIC_GLM_MAX_RETRIES", 1);
    }

    @Data
    public static class Admin {
        private String username = env("AIC_ADMIN_USER", "admin");
        private String password = env("AIC_ADMIN_PASSWORD", "admin123");
    }

    private static String root() {
        return System.getProperty("aic.project.root", Paths.get("").toAbsolutePath().toString());
    }

    private static String defaultDbPath() {
        String explicit = System.getProperty("AIC_DB_PATH", System.getenv("AIC_DB_PATH"));
        if (explicit != null && !explicit.trim().isEmpty()) {
            return explicit.trim();
        }
        return Paths.get(root(), "data", "app.db").toString();
    }

    private static String env(String key, String fallback) {
        String v = System.getProperty(key, System.getenv(key));
        return v == null || v.trim().isEmpty() ? fallback : v.trim();
    }

    private static int intEnv(String key, int fallback) {
        try {
            return Integer.parseInt(env(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public Path dbFile() {
        return Paths.get(dbPath).toAbsolutePath().normalize();
    }
}
