package com.cmsteamwork.cms.common;

/**
 * 统一响应体（<b>归属 H</b>，api-spec §1.4）：{@code {code, message, data}}。
 *
 * <p>除媒体出口（字节流）外所有响应都用它。失败时 {@code data} 为 {@code null}
 * 或校验明细；404 的响应体必须与“资源不存在”逐字节一致，因此只允许由
 * {@link #notFound()} 产生，不接受自定义 message（INV-09）。
 *
 * <p>工厂方法都做了泛型声明（{@code <T>}），这样同一个失败响应体既能用作
 * {@code ApiResponse<Void>}，也能用作 {@code ApiResponse<Object>}，
 * 不必在每个 {@code @ExceptionHandler} 里写强制转换。
 */
public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok() {
        return new ApiResponse<>(ErrorCode.OK.code(), ErrorCode.OK.message(), null);
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(ErrorCode.OK.code(), ErrorCode.OK.message(), data);
    }

    public static <T> ApiResponse<T> of(ErrorCode errorCode, T data) {
        return new ApiResponse<>(errorCode.code(), errorCode.message(), data);
    }

    public static <T> ApiResponse<T> error(ErrorCode errorCode) {
        return new ApiResponse<>(errorCode.code(), errorCode.message(), null);
    }

    /**
     * 统一的 404 响应体。这是全系统 404 的唯一构造入口：
     * 权限闸失败、归属闸失败、资源真的不存在，三者输出完全一致（SRS §4.4、X-ISO-04）。
     */
    public static <T> ApiResponse<T> notFound() {
        return error(ErrorCode.NOT_FOUND);
    }
}
