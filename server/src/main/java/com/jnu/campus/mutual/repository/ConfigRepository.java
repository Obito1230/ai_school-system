package com.jnu.campus.mutual.repository;

import com.jnu.campus.mutual.common.TimeUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台运行配置（键值对）。AI 接入参数保存在这里，管理端修改后立即生效，无需重启。
 */
@Repository
public class ConfigRepository {

    private final JdbcTemplate jdbc;

    public ConfigRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String get(String key) {
        List<String> rows = jdbc.query("SELECT config_value FROM app_configs WHERE config_key = ?",
                (rs, i) -> rs.getString(1), key);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public Map<String, String> all() {
        Map<String, String> map = new LinkedHashMap<>();
        jdbc.query("SELECT config_key, config_value FROM app_configs", rs -> {
            map.put(rs.getString("config_key"), rs.getString("config_value"));
        });
        return map;
    }

    public void set(String key, String value, String operator) {
        String now = TimeUtil.nowDb();
        int updated = jdbc.update("UPDATE app_configs SET config_value = ?, updated_by = ?, updated_at = ?"
                + " WHERE config_key = ?", value, operator, now, key);
        if (updated == 0) {
            jdbc.update("INSERT INTO app_configs(config_key, config_value, updated_by, updated_at)"
                    + " VALUES(?,?,?,?)", key, value, operator, now);
        }
    }

    public void delete(String key) {
        jdbc.update("DELETE FROM app_configs WHERE config_key = ?", key);
    }
}
