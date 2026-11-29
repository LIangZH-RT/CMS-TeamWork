package com.cmsteamwork.cms.common;

/**
 * 携带 {@link ErrorCode} 的业务异常（<b>归属 H</b>，与 {@link GlobalExceptionHandler} 配对）。
 *
 * <p>全代码库的业务拒绝都抛这个异常，由全局异常处理统一转成 {@code {code,message,data}} +
 * 对应 HTTP 状态码。<b>不要</b>在 Controller 里手写 {@code ResponseEntity.status(...)}：
 * 一旦两处写法并存，404 的“逐字节一致”就无法保证（INV-09）。
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object data;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public ApiException(ErrorCode errorCode, Object data) {
        super(errorCode.message());
        this.errorCode = errorCode;
        this.data = data;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public Object getData() {
        return data;
    }

    public static ApiException notFound() {
        return new ApiException(ErrorCode.NOT_FOUND);
    }

    public static ApiException of(ErrorCode errorCode) {
        return new ApiException(errorCode);
    }
}
