package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.jnu.campus.mutual.common.JsonUtil;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 模型输出解析：剥离 Markdown 围栏 + 按括号配对提取第一个 JSON 对象。
 * 旧版用 lastIndexOf('}') 截取，遇到"JSON 后面跟解释文字"会整段解析失败；
 * 这里改为括号配对（跳过字符串内的括号），容错更高。
 */
public final class AiJson {

    private AiJson() {
    }

    public static Map<String, Object> parseObject(String raw) {
        if (raw == null) {
            return null;
        }
        String text = stripFence(raw.trim());
        int start = text.indexOf('{');
        if (start >= 0) {
            int end = matchBrace(text, start);
            if (end > start) {
                try {
                    JsonNode node = JsonUtil.MAPPER.readTree(text.substring(start, end + 1));
                    if (node.isObject()) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> map = JsonUtil.MAPPER.convertValue(node, LinkedHashMap.class);
                        return map;
                    }
                } catch (Exception ignored) {
                    // 落到下面的裸文本兜底
                }
            }
        }
        String trimmed = text.trim();
        if (!trimmed.isEmpty() && trimmed.length() <= 200 && !trimmed.contains("{")) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("answer", trimmed);
            return fallback;
        }
        return null;
    }

    private static String stripFence(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        String t = text.substring(3);
        if (t.toLowerCase().startsWith("json")) {
            t = t.substring(4);
        }
        int end = t.lastIndexOf("```");
        if (end >= 0) {
            t = t.substring(0, end);
        }
        return t.trim();
    }

    /** 从 start 位置的 '{' 开始找配对的 '}'，跳过 JSON 字符串内的括号。 */
    private static int matchBrace(String s, int start) {
        int depth = 0;
        boolean inString = false;
        boolean escape = false;
        for (int i = start; i < s.length(); i++) {
            char c = s.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (c == '\\') {
                escape = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }
            if (inString) {
                continue;
            }
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    public static String str(Map<String, Object> map, String key, String fallback) {
        if (map == null) {
            return fallback;
        }
        Object v = map.get(key);
        return v == null ? fallback : String.valueOf(v).trim();
    }
}
