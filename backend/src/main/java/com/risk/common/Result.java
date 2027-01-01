package com.risk.common;

import java.time.Instant;

/**
 * 统一 HTTP 响应体。
 */
public class Result<T> {

    private final String code;
    private final String message;
    private final T data;
    private final Instant timestamp;

    public Result(String code, String message, T data, Instant timestamp) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.timestamp = timestamp;
    }

    public static <T> Result<T> ok(T data) {
        return new Result<>(ErrorCode.OK.getCode(), "success", data, Instant.now());
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(ErrorCode errorCode) {
        return fail(errorCode, errorCode.getMessage());
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        String resolvedMessage = (message == null || message.isBlank()) ? errorCode.getMessage() : message;
        return new Result<>(errorCode.getCode(), resolvedMessage, null, Instant.now());
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public T getData() {
        return data;
    }

    public Instant getTimestamp() {
        return timestamp;
    }
}
