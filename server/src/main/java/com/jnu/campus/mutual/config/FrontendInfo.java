package com.jnu.campus.mutual.config;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 前端构建信息：从打包进 jar 的 index.html 中解析入口 bundle 文件名。
 * 健康检查返回该值，便于判断浏览器加载的是不是最新包（排查缓存问题的关键证据）。
 */
@Component
public class FrontendInfo {

    private static final Pattern BUNDLE = Pattern.compile("assets/(index-[A-Za-z0-9_-]+\\.js)");

    private String bundle = "unknown";
    private long lastModified = 0L;

    @PostConstruct
    public void load() {
        ClassPathResource resource = new ClassPathResource("static/index.html");
        if (!resource.exists()) {
            return;
        }
        try (InputStream in = resource.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            Matcher m = BUNDLE.matcher(new String(out.toByteArray(), StandardCharsets.UTF_8));
            if (m.find()) {
                bundle = m.group(1);
            }
            lastModified = resource.lastModified();
        } catch (Exception ignored) {
            // 读不到不影响服务，健康检查显示 unknown
        }
    }

    public Map<String, Object> info() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("bundle", bundle);
        if (lastModified > 0) {
            map.put("index_last_modified", java.time.Instant.ofEpochMilli(lastModified)
                    .atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }
        return map;
    }
}
