package com.jnu.campus.mutual.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jnu.campus.mutual.config.AppProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JWT（HS256）实现，零第三方依赖。
 * 签发字段与旧版保持一致（sub/name/role/exclude_mine/iat/exp），旧 token 在有效期内仍可继续使用。
 */
@Component
public class JwtService {

    private static final ObjectMapper MAPPER = JsonUtil.MAPPER;
    private final String secret;
    private final int expireHours;

    public JwtService(AppProperties props) {
        this.secret = props.getJwt().getSecret();
        this.expireHours = props.getJwt().getExpireHours();
    }

    public String create(long userId, String username, String role) {
        long now = Instant.now().getEpochSecond();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", String.valueOf(userId));
        payload.put("name", username);
        payload.put("role", role);
        payload.put("exclude_mine", "admin".equals(role) ? "false" : "true");
        payload.put("iat", now);
        payload.put("exp", now + expireHours * 3600L);

        String header = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String body;
        try {
            body = b64(MAPPER.writeValueAsBytes(payload));
        } catch (Exception e) {
            throw new IllegalStateException("JWT 生成失败", e);
        }
        String signature = sign(header + "." + body);
        return header + "." + body + "." + signature;
    }

    /** 校验失败（签名不符 / 过期 / 结构异常）返回 null。 */
    public JsonNode decode(String token) {
        if (token == null) {
            return null;
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            return null;
        }
        String expected = sign(parts[0] + "." + parts[1]);
        if (!constantTimeEquals(expected, parts[2])) {
            return null;
        }
        try {
            byte[] json = Base64.getUrlDecoder().decode(pad(parts[1]));
            JsonNode node = MAPPER.readTree(json);
            long exp = node.path("exp").asLong(0);
            if (exp < Instant.now().getEpochSecond()) {
                return null;
            }
            return node;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return b64(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("JWT 签名失败", e);
        }
    }

    private static String b64(byte[] data) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    private static String pad(String s) {
        return s + "====".substring(0, (4 - s.length() % 4) % 4);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
