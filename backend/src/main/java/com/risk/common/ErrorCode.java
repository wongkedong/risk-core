package com.risk.common;

/**
 * 统一错误码枚举：与 HTTP 状态码、响应体 code 字符串一一对应。
 */
public enum ErrorCode {

    OK(200, "success"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权限访问"),
    NOT_FOUND(404, "资源不存在"),
    TOO_MANY_REQUESTS(429, "请求过于频繁"),
    QUERY_TIMEOUT(504, "查询超时"),
    INTERNAL_ERROR(500, "系统内部错误");

    private final int httpStatus;
    private final String message;

    ErrorCode(int httpStatus, String message) {
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return name();
    }

    public String getMessage() {
        return message;
    }
}
