package com.jnu.campus.mutual.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jnu.campus.mutual.common.JsonUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.net.ssl.SSLException;

/**
 * 智谱 GLM 客户端（OpenAI 兼容 /chat/completions），基于 JDK HttpURLConnection，
 * 不引入额外 SDK。
 *
 * <p>与旧版最大的区别：<b>不再静默吞异常</b>。每次调用都返回结构化结果
 * （HTTP 状态 / 错误码 / 耗时 / 模型），调用方据此决定降级并把原因透出到前端。</p>
 */
@Component
public class GlmClient {

    private static final Logger log = LoggerFactory.getLogger(GlmClient.class);

    public GlmResult chat(AiConfig cfg, String system, String user, double temperature, String scene) {
        if (!cfg.configured()) {
            GlmResult r = GlmResult.fail("NO_KEY", "未配置 API Key");
            r.setModel(cfg.getModel());
            return r;
        }
        ObjectNode payload = JsonUtil.MAPPER.createObjectNode();
        payload.put("model", cfg.getModel());
        payload.put("temperature", temperature);
        ArrayNode messages = payload.putArray("messages");
        if (system != null && !system.isEmpty()) {
            messages.addObject().put("role", "system").put("content", system);
        }
        messages.addObject().put("role", "user").put("content", user);
        return post(cfg, payload, scene);
    }

    public GlmResult vision(AiConfig cfg, String imageBase64, String prompt, String system) {
        if (!cfg.configured()) {
            GlmResult r = GlmResult.fail("NO_KEY", "未配置 API Key");
            r.setModel(cfg.getVlModel());
            return r;
        }
        ObjectNode payload = JsonUtil.MAPPER.createObjectNode();
        payload.put("model", cfg.getVlModel());
        payload.put("temperature", 0.1);
        ArrayNode messages = payload.putArray("messages");
        messages.addObject().put("role", "system").put("content", system);
        ObjectNode userMsg = messages.addObject();
        userMsg.put("role", "user");
        ArrayNode content = userMsg.putArray("content");
        ObjectNode image = content.addObject();
        image.put("type", "image_url");
        image.putObject("image_url").put("url", "data:image/jpeg;base64," + imageBase64);
        content.addObject().put("type", "text").put("text", prompt);
        return post(cfg, payload, "vision");
    }

    private GlmResult post(AiConfig cfg, ObjectNode payload, String scene) {
        int maxRetries = Math.max(0, cfg.getMaxRetries());
        GlmResult last = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            last = postOnce(cfg, payload, scene);
            last.setAttempts(attempt + 1);
            if (last.isOk() || !last.isRetryable()) {
                return last;
            }
            log.warn("GLM 调用失败将重试: scene={} code={} status={} msg={}",
                    scene, last.getErrorCode(), last.getHttpStatus(), last.getErrorMessage());
            try {
                Thread.sleep(300L * (attempt + 1));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return last;
            }
        }
        return last;
    }

    private GlmResult postOnce(AiConfig cfg, ObjectNode payload, String scene) {
        long start = System.currentTimeMillis();
        GlmResult result = new GlmResult();
        result.setModel(payload.path("model").asText(cfg.getModel()));
        HttpURLConnection conn = null;
        try {
            URL url = new URL(cfg.endpoint());
            Proxy proxy = parseProxy(cfg.getProxy());
            conn = (HttpURLConnection) (proxy == null ? url.openConnection() : url.openConnection(proxy));
            int readTimeout = Math.max(3, cfg.getTimeoutSeconds()) * 1000;
            conn.setConnectTimeout(Math.min(8000, readTimeout));
            conn.setReadTimeout(readTimeout);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + cfg.getApiKey());

            byte[] body = JsonUtil.MAPPER.writeValueAsBytes(payload);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }

            int status = conn.getResponseCode();
            result.setHttpStatus(status);
            String text = readBody(status >= 400 ? conn.getErrorStream() : conn.getInputStream());
            result.setLatencyMs(System.currentTimeMillis() - start);

            if (status >= 200 && status < 300) {
                JsonNode root = JsonUtil.MAPPER.readTree(text);
                JsonNode content = root.path("choices").path(0).path("message").path("content");
                if (content.isMissingNode() || content.isNull()) {
                    result.setOk(false);
                    result.setErrorCode("EMPTY_RESPONSE");
                    result.setErrorMessage("上游返回 200 但缺少 choices[0].message.content");
                    return result;
                }
                result.setOk(true);
                result.setText(content.asText());
                result.setUsage(root.path("usage").path("total_tokens").asInt(0));
                return result;
            }

            result.setOk(false);
            String message = extractError(text, status);
            result.setErrorCode(normalizeBusinessError(mapHttpError(status), message));
            result.setErrorMessage(message);
            log.warn("GLM 上游返回异常: scene={} status={} code={} msg={}",
                    scene, status, result.getErrorCode(), result.getErrorMessage());
            return result;
        } catch (SocketTimeoutException e) {
            result.setOk(false);
            result.setErrorCode("TIMEOUT");
            result.setErrorMessage("读取超时（" + cfg.getTimeoutSeconds() + "s）：" + e.getMessage());
        } catch (ConnectException e) {
            result.setOk(false);
            result.setErrorCode("CONNECT_ERROR");
            result.setErrorMessage("无法建立连接：" + e.getMessage());
        } catch (UnknownHostException e) {
            result.setOk(false);
            result.setErrorCode("DNS_ERROR");
            result.setErrorMessage("域名解析失败：" + e.getMessage());
        } catch (SSLException e) {
            result.setOk(false);
            result.setErrorCode("SSL_ERROR");
            result.setErrorMessage("TLS/证书错误：" + e.getMessage());
        } catch (IOException e) {
            result.setOk(false);
            result.setErrorCode("IO_ERROR");
            result.setErrorMessage("网络 I/O 错误：" + e.getMessage());
        } catch (Exception e) {
            result.setOk(false);
            result.setErrorCode("UNKNOWN_ERROR");
            result.setErrorMessage(e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            result.setLatencyMs(result.getLatencyMs() > 0 ? result.getLatencyMs()
                    : System.currentTimeMillis() - start);
            if (conn != null) {
                conn.disconnect();
            }
        }
        log.warn("GLM 调用失败: scene={} code={} msg={}", scene, result.getErrorCode(), result.getErrorMessage());
        return result;
    }

    private static Proxy parseProxy(String proxy) {
        if (proxy == null || proxy.trim().isEmpty()) {
            return null;
        }
        try {
            java.net.URI uri = java.net.URI.create(proxy.contains("://") ? proxy.trim()
                    : "http://" + proxy.trim());
            int port = uri.getPort() > 0 ? uri.getPort() : 8080;
            return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(uri.getHost(), port));
        } catch (Exception e) {
            log.warn("代理配置无法解析，将直连: {}", proxy);
            return null;
        }
    }

    private static String readBody(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String extractError(String body, int status) {
        try {
            JsonNode root = JsonUtil.MAPPER.readTree(body);
            JsonNode err = root.path("error");
            if (err.isObject()) {
                String code = err.path("code").asText("");
                String message = err.path("message").asText("");
                if (!message.isEmpty()) {
                    return (code.isEmpty() ? "" : "[" + code + "] ") + message;
                }
            }
            String message = root.path("message").asText("");
            if (!message.isEmpty()) {
                return message;
            }
        } catch (Exception ignored) {
            // 非 JSON 错误体，截断返回
        }
        String compact = body == null ? "" : body.replaceAll("\\s+", " ").trim();
        return compact.length() > 300 ? compact.substring(0, 300) : ("HTTP " + status);
    }

    private static String mapHttpError(int status) {
        switch (status) {
            case 400:
                return "BAD_REQUEST";
            case 401:
                return "INVALID_API_KEY";
            case 403:
                return "FORBIDDEN";
            case 404:
                return "MODEL_NOT_FOUND";
            case 429:
                return "RATE_LIMITED";
            case 500:
            case 502:
            case 503:
            case 504:
                return "UPSTREAM_ERROR";
            default:
                return "HTTP_" + status;
        }
    }

    /**
     * 智谱把部分业务错误放在 400 响应体里（如 1211 模型不存在、1302 并发超限），
     * 这里按错误信息归一化，避免前端只看到笼统的 BAD_REQUEST。
     */
    private static String normalizeBusinessError(String httpCode, String message) {
        String m = message == null ? "" : message;
        if (m.contains("1211") || m.contains("模型不存在") || m.contains("模型代码")) {
            return "MODEL_NOT_FOUND";
        }
        if (m.contains("1302") || m.contains("访问量过大") || m.contains("并发") || m.contains("限流")) {
            return "RATE_LIMITED";
        }
        if (m.contains("1113") || m.contains("余额") || m.contains("欠费") || m.contains("额度")) {
            return "INSUFFICIENT_QUOTA";
        }
        if (m.contains("认证失败") || m.contains("令牌") || m.contains("API Key")) {
            return "INVALID_API_KEY";
        }
        return httpCode;
    }

    /** 结构化调用结果。 */
    public static class GlmResult {
        private boolean ok;
        private String text;
        private int httpStatus;
        private long latencyMs;
        private String model = "";
        private String errorCode = "";
        private String errorMessage = "";
        private int attempts;
        private int usage;

        public static GlmResult fail(String code, String message) {
            GlmResult r = new GlmResult();
            r.ok = false;
            r.errorCode = code;
            r.errorMessage = message;
            return r;
        }

        public boolean isRetryable() {
            return "TIMEOUT".equals(errorCode) || "CONNECT_ERROR".equals(errorCode)
                    || "UPSTREAM_ERROR".equals(errorCode) || "IO_ERROR".equals(errorCode);
        }

        public boolean isOk() {
            return ok;
        }

        public void setOk(boolean ok) {
            this.ok = ok;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public int getHttpStatus() {
            return httpStatus;
        }

        public void setHttpStatus(int httpStatus) {
            this.httpStatus = httpStatus;
        }

        public long getLatencyMs() {
            return latencyMs;
        }

        public void setLatencyMs(long latencyMs) {
            this.latencyMs = latencyMs;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getErrorCode() {
            return errorCode;
        }

        public void setErrorCode(String errorCode) {
            this.errorCode = errorCode;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }

        public int getAttempts() {
            return attempts;
        }

        public void setAttempts(int attempts) {
            this.attempts = attempts;
        }

        public int getUsage() {
            return usage;
        }

        public void setUsage(int usage) {
            this.usage = usage;
        }

        public Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("ok", ok);
            map.put("http_status", httpStatus);
            map.put("latency_ms", latencyMs);
            map.put("model", model);
            map.put("error_code", errorCode);
            map.put("error_message", errorMessage);
            map.put("attempts", attempts);
            return map;
        }
    }
}
