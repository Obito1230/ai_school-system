package com.jnu.campus.mutual.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局错误处理：所有错误都以统一结构返回，前端只需读 detail。
 * 相比旧版新增 code / timestamp，便于前端区分"业务校验失败"与"上游依赖失败"。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(ApiException e) {
        return body(e.getStatus(), e.getMessage(), e.getCode());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    public ResponseEntity<Map<String, Object>> handleValidation(BindException e) {
        FieldError first = e.getBindingResult().getFieldError();
        String message = first == null ? "参数校验失败" : first.getDefaultMessage();
        return body(400, message, "VALIDATION_ERROR");
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraint(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .findFirst().map(ConstraintViolation::getMessage).orElse("参数校验失败");
        return body(400, message, "VALIDATION_ERROR");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(MissingServletRequestParameterException e) {
        return body(400, "缺少参数: " + e.getParameterName(), "VALIDATION_ERROR");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException e) {
        return body(400, "请求体格式不正确，应为合法 JSON", "BAD_REQUEST");
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethod(Exception e) {
        return body(405, "请求方法不支持：请检查 GET / POST / PUT / DELETE", "METHOD_NOT_ALLOWED");
    }

    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMediaType(Exception e) {
        return body(415, "Content-Type 不支持，请使用 application/json", "UNSUPPORTED_MEDIA_TYPE");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, Object>> handleDb(DataAccessException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("SQLITE_BUSY") || message.contains("SQLITE_READONLY")
                || message.contains("database is locked") || message.contains("readonly database")) {
            log.warn("数据库并发冲突: {}", message);
            return body(409, "这一下操作有点挤，请稍后再试一次", "DB_BUSY");
        }
        log.error("数据库异常", e);
        return body(500, "数据存储异常，请稍后重试", "DB_ERROR");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleOther(Exception e) {
        log.error("未处理异常", e);
        return body(500, "服务器内部错误，请稍后重试", "INTERNAL_ERROR");
    }

    private ResponseEntity<Map<String, Object>> body(int status, String detail, String code) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("detail", detail);
        map.put("code", code);
        map.put("status", status);
        map.put("timestamp", TimeUtil.nowIso());
        return ResponseEntity.status(HttpStatus.valueOf(status)).body(map);
    }
}
