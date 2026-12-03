package com.jnu.campus.mutual.common;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 密码哈希：PBKDF2-HMAC-SHA256 / 100000 轮，格式 {@code pbkdf2$salt$hex}。
 * 与旧版 Python 实现完全一致，因此切换后端后历史账号密码仍然可用。
 */
public final class PasswordUtil {

    private static final int ITERATIONS = 100_000;
    private static final int KEY_LENGTH = 256;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    public static String hash(String plain) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        String saltHex = toHex(salt);
        byte[] digest = pbkdf2(plain.toCharArray(), saltHex.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return "pbkdf2$" + saltHex + "$" + toHex(digest);
    }

    public static boolean verify(String plain, String stored) {
        if (plain == null || stored == null) {
            return false;
        }
        String[] parts = stored.split("\\$");
        if (parts.length != 3 || !"pbkdf2".equals(parts[0])) {
            return false;
        }
        byte[] digest = pbkdf2(plain.toCharArray(), parts[1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return MessageDigest.isEqual(toHex(digest).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                parts[2].getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static byte[] pbkdf2(char[] password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("PBKDF2 不可用", e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
