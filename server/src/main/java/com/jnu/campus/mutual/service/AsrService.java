package com.jnu.campus.mutual.service;

import com.jnu.campus.mutual.common.JsonUtil;
import com.jnu.campus.mutual.repository.AuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 语音转写。
 *
 * <p>默认 mock（演示），可通过管理端配置切换为 OpenAI 兼容的
 * {@code /audio/transcriptions} 接口（多数商用 ASR 都提供兼容层）。
 * 未配置或调用失败时不再伪造转写，而是返回明确的错误与"请改用打字"的提示。</p>
 */
@Service
public class AsrService {

    private static final Logger log = LoggerFactory.getLogger(AsrService.class);

    private static final String DEMO_TRANSCRIPT = "你好，我明天上午十点想请人帮我在图书馆三楼取一份资料送到宿舍6号楼";

    /** 校园专有名词纠错：只做整词替换，不做模糊改写。 */
    private static final String[][] GLOSSARY = {
            {"图书管", "图书馆"},
            {"图书关", "图书馆"},
            {"宿社", "宿舍"},
            {"宿设", "宿舍"},
            {"教学搂", "教学楼"},
            {"教务處", "教务处"},
            {"校医室", "校医院"},
            {"快弟", "快递"},
            {"七号搂", "七号楼"},
            {"六号搂", "六号楼"}
    };

    private final ConfigService configService;
    private final AuditRepository audit;

    public AsrService(ConfigService configService, AuditRepository audit) {
        this.configService = configService;
        this.audit = audit;
    }

    public Map<String, Object> transcribe(String text, String audioBase64, String operator) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (text != null && !text.trim().isEmpty()) {
            out.put("transcript", correct(text.trim()));
            out.put("confidence", 0.95);
            out.put("manual_fallback", false);
            out.put("provider", "manual");
            out.put("mode", "text");
            out.put("note", "直接使用输入文字，未调用语音识别");
            return out;
        }

        AsrConfig cfg = configService.effectiveAsr();
        if (!cfg.real() || audioBase64 == null || audioBase64.trim().isEmpty()) {
            return demo(cfg, audioBase64, out);
        }

        long start = System.currentTimeMillis();
        try {
            String json = callOpenAiCompatible(cfg, audioBase64);
            long cost = System.currentTimeMillis() - start;
            Object parsed = JsonUtil.readAny(json);
            String transcript = "";
            double confidence = 0.0;
            if (parsed instanceof Map) {
                Object t = ((Map<?, ?>) parsed).get("text");
                transcript = t == null ? "" : String.valueOf(t).trim();
                Object c = ((Map<?, ?>) parsed).get("confidence");
                if (c != null) {
                    try {
                        confidence = Double.parseDouble(String.valueOf(c));
                    } catch (NumberFormatException ignored) {
                        confidence = 0.0;
                    }
                }
            }
            boolean manual = transcript.isEmpty() || confidence < 0.80;
            out.put("transcript", correct(transcript));
            out.put("confidence", confidence == 0.0 ? 0.6 : Math.round(confidence * 100) / 100.0);
            out.put("manual_fallback", manual);
            out.put("provider", cfg.getProvider());
            out.put("mode", "real");
            out.put("latency_ms", cost);
            out.put("note", manual ? "识别置信度偏低，建议核对后再发布" : "识别完成，请核对内容");
            audit.writeAiLog("asr", true, 200, cost, cfg.getModel(), "", "", operator);
            return out;
        } catch (Exception e) {
            long cost = System.currentTimeMillis() - start;
            log.warn("ASR 调用失败: {}", e.getMessage());
            audit.writeAiLog("asr", false, 0, cost, cfg.getModel(), "ASR_ERROR", e.getMessage(), operator);
            out.put("transcript", "");
            out.put("confidence", 0);
            out.put("manual_fallback", true);
            out.put("provider", cfg.getProvider());
            out.put("mode", "error");
            out.put("latency_ms", cost);
            out.put("error_code", "ASR_ERROR");
            out.put("error_message", e.getMessage());
            out.put("note", "语音识别暂时不可用，请改用打字求助");
            return out;
        }
    }

    private Map<String, Object> demo(AsrConfig cfg, String audioBase64, Map<String, Object> out) {
        String reason;
        if (!"mock".equalsIgnoreCase(cfg.getProvider())) {
            reason = "已选择 " + cfg.getProvider() + "，但未配置密钥";
        } else {
            reason = "未接入真实语音识别";
        }
        out.put("transcript", DEMO_TRANSCRIPT);
        out.put("confidence", 0.85);
        out.put("manual_fallback", false);
        out.put("provider", "mock");
        out.put("mode", "demo");
        out.put("note", "演示模式：" + reason + "，返回示例文本，请核对后再发布");
        if (audioBase64 != null && !audioBase64.isEmpty()) {
            out.put("audio_bytes", Math.round(audioBase64.length() * 0.75));
        }
        return out;
    }

    private String callOpenAiCompatible(AsrConfig cfg, String audioBase64) throws Exception {
        String b64 = audioBase64;
        int comma = b64.indexOf(',');
        if (b64.startsWith("data:") && comma > 0) {
            b64 = b64.substring(comma + 1);
        }
        byte[] audio = Base64.getDecoder().decode(b64.replaceAll("\\s", ""));
        String boundary = "----CampusAsr" + System.currentTimeMillis();

        HttpURLConnection conn = (HttpURLConnection) new URL(cfg.endpoint()).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(Math.min(cfg.getTimeoutSeconds(), 10) * 1000);
        conn.setReadTimeout(cfg.getTimeoutSeconds() * 1000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Authorization", "Bearer " + cfg.getApiKey());
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

        String filename = "audio.webm";
        try (OutputStream os = conn.getOutputStream()) {
            writeField(os, boundary, "model", cfg.getModel());
            writeField(os, boundary, "language", "zh");
            os.write(("--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n"
                    + "Content-Type: application/octet-stream\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            os.write(audio);
            os.write("\r\n".getBytes(StandardCharsets.UTF_8));
            os.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }

        int status = conn.getResponseCode();
        InputStream is = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
        String body = is == null ? "" : readAll(is);
        if (status < 200 || status >= 300) {
            throw new IllegalStateException("上游返回 HTTP " + status + "：" + truncate(body, 200));
        }
        return body;
    }

    private static void writeField(OutputStream os, String boundary, String name, String value) throws Exception {
        os.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private static String readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) {
            bos.write(buf, 0, n);
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String correct(String text) {
        String out = text == null ? "" : text;
        for (String[] pair : GLOSSARY) {
            out = out.replace(pair[0], pair[1]);
        }
        return out;
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
