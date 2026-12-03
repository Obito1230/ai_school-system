package com.jnu.campus.mutual.service;

/** ASR 生效配置（数据库 > .env > 默认值），与 AI 配置分开存，互不影响。 */
public class AsrConfig {

    private String provider = "mock";
    private String apiKey = "";
    private String baseUrl = "https://api.openai.com/v1";
    private String model = "whisper-1";
    private int timeoutSeconds = 15;

    public boolean real() {
        return "openai".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isEmpty();
    }

    public String endpoint() {
        String base = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        return base + "/audio/transcriptions";
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider == null || provider.isEmpty() ? "mock" : provider;
    }

    public String getApiKey() {
        return apiKey == null ? "" : apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }
}
