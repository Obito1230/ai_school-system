package com.jnu.campus.mutual.common;

/**
 * 业务异常：统一由 GlobalExceptionHandler 转换为 {"detail": "...", "code": "..."}。
 */
public class ApiException extends RuntimeException {

    private final int status;
    private final String code;

    public ApiException(int status, String message) {
        this(status, message, codeOf(status));
    }

    public ApiException(int status, String message, String code) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    private static String codeOf(int status) {
        switch (status) {
            case 400:
                return "BAD_REQUEST";
            case 401:
                return "UNAUTHORIZED";
            case 403:
                return "FORBIDDEN";
            case 404:
                return "NOT_FOUND";
            case 409:
                return "CONFLICT";
            case 429:
                return "TOO_MANY_REQUESTS";
            default:
                return status >= 500 ? "INTERNAL_ERROR" : "ERROR";
        }
    }

    public static ApiException badRequest(String message) {
        return new ApiException(400, message);
    }

    public static ApiException notFound(String message) {
        return new ApiException(404, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(403, message);
    }

    /** 并发冲突：同一工单被两人同时操作时使用，前端据此刷新详情。 */
    public static ApiException conflict(String message) {
        return new ApiException(409, message);
    }
}
