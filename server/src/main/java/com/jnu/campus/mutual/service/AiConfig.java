package com.jnu.campus.mutual.service;

import lombok.Data;

/** 一次 AI 调用实际使用的配置（数据库配置 > 环境变量 > 默认值）。 */
@Data
public class AiConfig {
    private String apiKey = "";
    private String baseUrl = "https://open.bigmodel.cn/api/paas/v4";
    private String model = "glm-4-flash";
    private String vlModel = "glm-4v-flash";
    private int timeoutSeconds = 20;
    private String proxy = "";
    private int maxRetries = 1;

    public boolean configured() {
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    public String endpoint() {
        return baseUrl.replaceAll("/+$", "") + "/chat/completions";
    }
}
