package com.jnu.campus.mutual.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * 极简 .env 加载器：只做一件事——把 KEY=VALUE 注入 System Properties。
 *
 * <p>与旧版 Python 实现相比增加了三点修正：</p>
 * <ol>
 *   <li>支持去除值两侧的引号（旧实现会把 {@code "sk-xxx"} 的引号一起带进 Authorization 头）；</li>
 *   <li>支持 {@code #} 行尾注释与空值跳过；</li>
 *   <li>项目根目录显式写入 {@code aic.project.root}，避免"从不同目录启动就读不到 .env"。</li>
 * </ol>
 */
public final class DotenvLoader {

    private DotenvLoader() {
    }

    public static void load() {
        Path root = resolveProjectRoot();
        System.setProperty("aic.project.root", root.toString());
        Path envFile = root.resolve(".env");
        if (!Files.exists(envFile)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(envFile, StandardCharsets.UTF_8);
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) {
                    continue;
                }
                int idx = line.indexOf('=');
                String key = line.substring(0, idx).trim();
                String value = stripInlineComment(line.substring(idx + 1).trim());
                value = unquote(value);
                if (key.isEmpty() || value.isEmpty()) {
                    continue;
                }
                // 已存在的系统环境变量优先，避免 .env 覆盖部署环境注入的密钥
                if (System.getProperty(key) == null && System.getenv(key) == null) {
                    System.setProperty(key, value);
                }
            }
        } catch (IOException ignored) {
            // 读不到 .env 时退回纯环境变量 / 默认值，服务仍可启动（AI 自动降级）
        }
    }

    private static String stripInlineComment(String value) {
        if (value.startsWith("\"") || value.startsWith("'")) {
            return value;
        }
        int hash = value.indexOf(" #");
        return hash > 0 ? value.substring(0, hash).trim() : value;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }

    /**
     * 定位项目根目录：优先显式参数，其次从工作目录向上找同时包含 server 与 frontend 的目录。
     */
    private static Path resolveProjectRoot() {
        String explicit = System.getProperty("AIC_PROJECT_ROOT");
        if (explicit == null || explicit.isEmpty()) {
            explicit = System.getenv("AIC_PROJECT_ROOT");
        }
        if (explicit != null && !explicit.isEmpty()) {
            Path p = Paths.get(explicit).toAbsolutePath().normalize();
            if (Files.isDirectory(p)) {
                return p;
            }
        }
        Path cursor = Paths.get("").toAbsolutePath().normalize();
        for (int i = 0; i < 5 && cursor != null; i++) {
            if (Files.isDirectory(cursor.resolve("server")) && Files.isDirectory(cursor.resolve("frontend"))) {
                return cursor;
            }
            cursor = cursor.getParent();
        }
        return Paths.get("").toAbsolutePath().normalize();
    }
}
