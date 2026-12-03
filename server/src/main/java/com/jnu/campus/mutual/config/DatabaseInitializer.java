package com.jnu.campus.mutual.config;

import com.jnu.campus.mutual.common.PasswordUtil;
import com.jnu.campus.mutual.common.TimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

/**
 * 启动初始化：建表（IF NOT EXISTS，可作用在旧库上）+ 幂等种子数据。
 * 旧库 data/app.db 可直接复用，历史账号/工单/审计日志保持不变。
 */
@Component
public class DatabaseInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseInitializer.class);

    private final JdbcTemplate jdbc;
    private final AppProperties props;

    public DatabaseInitializer(JdbcTemplate jdbc, AppProperties props) {
        this.jdbc = jdbc;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        createSchema();
        seedUsers();
        seedElderDemoUser();
        seedRiskRules();
        seedCreditRules();
        log.info("数据库就绪: {}", props.dbFile());

        // 打印"实际生效"的 AI 配置（DB 优先于 .env），避免启动日志与实际调用不一致
        String model = configOr("ai.model", props.getAi().getModel());
        String baseUrl = configOr("ai.baseUrl", props.getAi().getBaseUrl());
        String key = configOr("ai.apiKey", props.getAi().getApiKey());
        int timeout = intConfigOr("ai.timeout", props.getAi().getTimeoutSeconds());
        log.info("AI 配置(生效): model={} baseUrl={} key={} timeout={}s proxy={}",
                model, baseUrl,
                key.isEmpty() ? "未配置(自动降级规则引擎)" : "已配置(len=" + key.length() + ")",
                timeout,
                configOr("ai.proxy", props.getAi().getProxy()).isEmpty() ? "直连"
                        : configOr("ai.proxy", props.getAi().getProxy()));
    }

    private String configOr(String key, String fallback) {
        try {
            String v = jdbc.queryForObject("SELECT config_value FROM app_configs WHERE config_key = ?",
                    String.class, key);
            return v == null || v.trim().isEmpty() ? fallback : v.trim();
        } catch (Exception e) {
            return fallback;
        }
    }

    private int intConfigOr(String key, int fallback) {
        try {
            return Integer.parseInt(configOr(key, String.valueOf(fallback)));
        } catch (Exception e) {
            return fallback;
        }
    }

    private void createSchema() throws Exception {
        ClassPathResource resource = new ClassPathResource("schema.sql");
        String sql;
        try (java.io.InputStream in = resource.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            sql = new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
        StringBuilder cleaned = new StringBuilder();
        for (String line : sql.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("--") || trimmed.isEmpty()) {
                continue;
            }
            cleaned.append(line).append('\n');
        }
        for (String statement : cleaned.toString().split(";")) {
            if (!statement.trim().isEmpty()) {
                jdbc.execute(statement.trim());
            }
        }
    }

    private void seedUsers() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String now = TimeUtil.nowDb();
        insertUser(props.getAdmin().getUsername(), props.getAdmin().getPassword(),
                "系统管理员", "admin", "default", now);
        insertUser("stu01", "123456", "张同学", "student", "信息学院", now);
        insertUser("stu02", "123456", "李同学", "student", "信息学院", now);
        log.info("已创建默认账号 admin/stu01/stu02");
    }

    private void seedElderDemoUser() {
        try {
            Integer exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM users WHERE username = 'elder01'", Integer.class);
            if (exists != null && exists > 0) {
                return;
            }
            insertUser("elder01", "123456", "王老师", "senior", "离退休处", TimeUtil.nowDb());
            log.info("已创建适老端演示账号 elder01/123456");
        } catch (Exception e) {
            log.warn("创建适老端演示账号失败：{}", e.getMessage());
        }
    }

    private void insertUser(String username, String password, String realName, String role,
                            String tenantId, String now) {
        jdbc.update("INSERT INTO users(username, password_hash, real_name, role, tenant_id, credit_score,"
                        + " is_active, created_at, updated_at) VALUES(?,?,?,?,?,100,1,?,?)",
                username, PasswordUtil.hash(password), realName, role, tenantId, now, now);
    }

    private void seedRiskRules() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM risk_rules", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String now = TimeUtil.nowDb();
        List<Object[]> rows = Arrays.asList(
                new Object[]{"task_type", "task_type=='代办跑腿'", "L2", "warn_manual_review", "", "初始种子规则"},
                new Object[]{"task_type", "'维修' in task_type or '搬运' in task_type", "L3",
                        "block_and_guide", "校内后勤服务中心 / 校园保卫处", "初始种子规则"},
                new Object[]{"urgency", "urgency=='特急'", "L2", "warn_manual_review", "", "初始种子规则"}
        );
        for (Object[] row : rows) {
            jdbc.update("INSERT INTO risk_rules(dimension, condition, level, action, official_channel_ref,"
                            + " version, updated_by, adjust_reason, created_at, updated_at) VALUES(?,?,?,?,?,1,'seed',?,?,?)",
                    row[0], row[1], row[2], row[3], row[4], row[5], now, now);
        }
    }

    private void seedCreditRules() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM credit_rules", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        String now = TimeUtil.nowDb();
        Object[][] rows = {
                {"publish_reward", "publish", "守约", 2},
                {"accept_reward", "accept", "守约", 1},
                {"complete_reward", "complete", "凭证核验通过", 5},
                {"rate_reward", "rate", "守约", 1},
                {"breach_penalty", "complete", "失信", -10}
        };
        for (Object[] row : rows) {
            jdbc.update("INSERT INTO credit_rules(rule_code, event, condition, delta, enabled, version,"
                            + " updated_by, created_at, updated_at) VALUES(?,?,?,?,1,1,'seed',?,?)",
                    row[0], row[1], row[2], row[3], now, now);
        }
    }
}
