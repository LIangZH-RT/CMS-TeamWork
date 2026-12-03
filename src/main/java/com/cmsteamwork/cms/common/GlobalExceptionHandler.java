package com.cmsteamwork.cms.common;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全局异常处理（<b>归属 H</b>，team-division.md §2.1 H；api-spec §1.4、§2.3、§3.3）。
 *
 * <p>B 在 M0 骨架里先放一份可用的最小实现，H 的 common PR 合并后以 H 的版本为准。
 * 这里承担两件与安全直接相关的事：
 * <ol>
 *   <li><b>404 逐字节一致</b>：任何“不存在 / 无权限 / 不是你的资源”都走同一个
 *       {@code ApiResponse.notFound()}，不携带明细（INV-09、SRS §4.4）；</li>
 *   <li><b>不存在的路径也是 404</b>：没有 Boot 的默认错误处理，必须自己接住
 *       {@link NoHandlerFoundException} / {@link NoResourceFoundException}，
 *       否则未登录访问不存在的 {@code /api/**} 会得到 401 而不是 404（api-spec §3.3 末注）。</li>
 * </ol>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 业务拒绝：状态码与 code 都已在 ErrorCode 里定死。 */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Object>> handleApiException(ApiException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        if (errorCode == ErrorCode.NOT_FOUND) {
            return ResponseEntity.status(404).body(ApiResponse.notFound());
        }
        return ResponseEntity.status(errorCode.httpStatus())
                .body(ApiResponse.of(errorCode, ex.getData()));
    }

    /**
     * 留痕字段规则被违反（AUD-01～08）：调用方代码错误，记录规则编号后整体回滚（schema §6.2）。
     *
     * <p><b>归属 H</b>（{@code common/}）；本分支提交它是为了让 {@code audit/AuditWriter} 能编译，
     * 待 H 认领（见 {@code audit/package-info.java} 的 TEAM-ACK 说明）。
     */
    @ExceptionHandler(AuditRuleViolationException.class)
    public ResponseEntity<ApiResponse<Object>> handleAuditRuleViolation(AuditRuleViolationException ex) {
        log.error("留痕字段规则被违反：{}", ex.ruleCode(), ex);
        return ResponseEntity.status(500).body(ApiResponse.error(ErrorCode.INTERNAL_ERROR));
    }

    /** 不存在的路径 / 不存在的静态资源：一律 404，不论是否登录。 */
    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNoHandler(Exception ex) {
        return ResponseEntity.status(404).body(ApiResponse.notFound());
    }

    /** 请求方法不支持：按“该接口不存在”处理，避免 405 成为一条未定义的响应分支。 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(404).body(ApiResponse.notFound());
    }

    /** 请求体无法解析：未知字段 → 40001 FIELD_NOT_WRITABLE；提交轮次字段 → 40010；其余 → 40000。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> handleNotReadable(HttpMessageNotReadableException ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof UnrecognizedPropertyException unrecognized) {
            Map<String, Object> data = new LinkedHashMap<>();
            List<Map<String, String>> errors = new ArrayList<>();
            errors.add(Map.of(
                    "field", String.valueOf(unrecognized.getPropertyName()),
                    "reason", "未定义或不可写的字段"));
            data.put("field_errors", errors);
            return ResponseEntity.status(400)
                    .body(ApiResponse.of(ErrorCode.FIELD_NOT_WRITABLE, data));
        }
        // api-spec §3.3 40010：提交轮次标识「格式无效」也包括 JSON 类型解析失败，
        // 只认 submission_id / submissionId 这一个字段，不扩大到其他反序列化错误。
        if (cause instanceof JsonMappingException mapping && isSubmissionIdField(mapping)) {
            return ResponseEntity.status(400).body(ApiResponse.error(ErrorCode.SUBMISSION_ID_INVALID));
        }
        return ResponseEntity.status(400).body(ApiResponse.error(ErrorCode.PARAM_INVALID));
    }

    /** 解析失败的位置是否落在提交轮次字段上（批量请求里的 {@code items[i].submission_id} 同样命中）。 */
    private static boolean isSubmissionIdField(JsonMappingException ex) {
        for (JsonMappingException.Reference reference : ex.getPath()) {
            String fieldName = reference.getFieldName();
            if (fieldName != null && fieldName.replace("_", "").equalsIgnoreCase("submissionId")) {
                return true;
            }
        }
        return false;
    }

    /** {@code @Valid} 校验失败：400，带上字段明细（api-spec §1.4）。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> handleInvalidArgument(MethodArgumentNotValidException ex) {
        List<Map<String, String>> errors = new ArrayList<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.add(Map.of(
                    "field", fieldError.getField(),
                    "reason", fieldError.getDefaultMessage() == null ? "不合法" : fieldError.getDefaultMessage()));
        }
        return ResponseEntity.status(400)
                .body(ApiResponse.of(ErrorCode.PARAM_INVALID, Map.of("field_errors", errors)));
    }

    /** Spring 6.1 起的方法级参数校验失败。 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Object>> handleMethodValidation(HandlerMethodValidationException ex) {
        return ResponseEntity.status(400).body(ApiResponse.error(ErrorCode.PARAM_INVALID));
    }

    /** 缺少必填查询参数、参数类型不匹配。 */
    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Object>> handleBadRequest(Exception ex) {
        return ResponseEntity.status(400).body(ApiResponse.error(ErrorCode.PARAM_INVALID));
    }

    /** 上传超过 web.xml 的 multipart 上限。 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.status(400).body(ApiResponse.error(ErrorCode.MEDIA_TOO_LARGE));
    }

    /** 兜底：不把堆栈或 SQL 信息回给客户端（不泄露实现细节）。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> handleUnexpected(Exception ex) {
        log.error("未处理的服务端异常", ex);
        return ResponseEntity.status(500).body(ApiResponse.error(ErrorCode.INTERNAL_ERROR));
    }
}
