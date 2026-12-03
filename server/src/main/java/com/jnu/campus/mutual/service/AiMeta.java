package com.jnu.campus.mutual.service;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 调用元信息：随业务响应一起返回，让前端/验收人一眼看出
 * "这次是模型生成还是规则降级、为什么降级、耗时多少"。
 * 这是对旧版"静默吞异常、无 mode 字段"的直接修复。
 */
@Data
public class AiMeta {

    private String mode;            // llm / rule_fallback / guard / deterministic
    private String model;
    private long latencyMs;
    private String fallbackReason;
    private String errorCode;
    private int attempts;

    public static AiMeta llm(String model, long latencyMs, int attempts) {
        AiMeta m = new AiMeta();
        m.mode = "llm";
        m.model = model;
        m.latencyMs = latencyMs;
        m.attempts = attempts;
        return m;
    }

    public static AiMeta fallback(String reason, String model, long latencyMs, String errorCode) {
        AiMeta m = new AiMeta();
        m.mode = "rule_fallback";
        m.model = model;
        m.latencyMs = latencyMs;
        m.fallbackReason = reason;
        m.errorCode = errorCode;
        return m;
    }

    public static AiMeta deterministic(String detail) {
        AiMeta m = new AiMeta();
        m.mode = "deterministic";
        m.fallbackReason = detail;
        return m;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("mode", mode);
        map.put("model", model);
        map.put("latency_ms", latencyMs);
        map.put("fallback_reason", fallbackReason);
        map.put("error_code", errorCode);
        map.put("attempts", attempts);
        return map;
    }
}
