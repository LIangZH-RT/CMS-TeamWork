package com.cmsteamwork.cms.common.aop;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.enums.OplogModule;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 系统操作日志切面（<b>归属 H</b>，SRS BR-OPLOG-001～005、architecture.md §5.7）。
 *
 * <p><b>顺序是安全语义</b>：本切面 {@code @Order(1)} 在权限切面 {@code @Order(2)} 之外，
 * 所以权限失败（404）也会留下一条失败日志；反过来权限切面在外时，日志切面根本不会执行
 * （architecture §5.2、§5.7）。
 *
 * <p>采集范围与排除项：
 * <ul>
 *   <li>只记 POST / PUT / PATCH / DELETE；GET 即使误标注解也不写（本表 CHECK 也不接受）。</li>
 *   <li>401 / 403 / 参数绑定失败 / 不存在的路径在拦截器或参数绑定阶段就被拒绝，
 *       根本不会进入切面（SRS BR-OPLOG-001 的例外）。</li>
 *   <li>不记请求体、密码、登录失败时尝试的登录名（BR-OPLOG-003）。</li>
 *   <li>写日志失败不影响业务：交给异步写入器吞掉并记应用日志（BR-OPLOG-004）。</li>
 * </ul>
 *
 * <p>操作人来源：普通接口取本次请求的 {@link OperatorIdResolver}（实现由 {@code audit/} 适配
 * {@code CurrentUserHolder}）；登录成功时请求线程里还没有当前用户，按 architecture §5.7
 * 从方法返回的 {@code user_id} 取。登录失败没有操作人，记为匿名。
 */
// H：操作日志切面。写接口标了 @OperationLog 就会进来，成功失败都记一条。
@Aspect
@Component
@Order(1)
public class OperationLogAspect {

    private static final Logger log = LoggerFactory.getLogger(OperationLogAspect.class);

    /** 数据库 CHECK：只接受这四种写方法。 */
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    /** 数据库 CHECK：{@code operation REGEXP '^[A-Z][A-Z_]*$'}。 */
    private static final Pattern OPERATION_PATTERN = Pattern.compile("^[A-Z][A-Z_]*$");

    private static final int OPERATION_MAX_LENGTH = 24;
    private static final int TARGET_TYPE_MAX_LENGTH = 16;
    private static final int REQUEST_URI_MAX_LENGTH = 200;
    private static final int CLIENT_IP_MAX_LENGTH = 45;

    private final OperationLogWriter writer;
    private final OperatorIdResolver operatorIdResolver;
    private final Clock clock;
    private final SpelExpressionParser expressionParser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    public OperationLogAspect(OperationLogWriter writer,
                              OperatorIdResolver operatorIdResolver,
                              Clock clock) {
        this.writer = writer;
        this.operatorIdResolver = operatorIdResolver;
        this.clock = clock;
    }

    @Around("@annotation(operationLog)")
    public Object log(ProceedingJoinPoint joinPoint, OperationLog operationLog) throws Throwable {
        long startedAtNanos = System.nanoTime();
        // 先拿当前用户；登录成功的请求这时 ThreadLocal 里还没人，后面再从返回值补。
        Long operatorId = operatorIdResolver.currentOperatorId();

        HttpServletRequest request = currentRequest();
        String httpMethod = request == null ? null : request.getMethod();
        String requestUri = request == null ? null : truncate(request.getRequestURI(), REQUEST_URI_MAX_LENGTH);
        String clientIp = request == null ? null : truncate(clientIp(request), CLIENT_IP_MAX_LENGTH);

        boolean success = false;
        Integer errorCode = null;
        Object result = null;
        try {
            result = joinPoint.proceed();
            success = true;
            return result;
        } catch (Throwable failure) {
            errorCode = errorCodeOf(failure);
            throw failure;
        } finally {
            // 不管业务抛不抛异常，finally 里都要把日志丢出去，不能影响原异常。
            // 登录成功：请求线程里还没有当前用户，从返回体的 user_id 取（architecture §5.7）
            if (operatorId == null && success) {
                operatorId = loginOperatorId(operationLog, result);
            }
            dispatch(joinPoint, operationLog, operatorId, httpMethod, requestUri, clientIp,
                    success, errorCode, startedAtNanos, result);
        }
    }

    private void dispatch(ProceedingJoinPoint joinPoint, OperationLog operationLog, Long operatorId,
                          String httpMethod, String requestUri, String clientIp,
                          boolean success, Integer errorCode, long startedAtNanos, Object result) {
        try {
            // 注解写错属于代码问题，记一条错误日志后跳过，不让业务跟着挂。
            String moduleCode = validatedModule(operationLog);
            String operation = validatedOperation(operationLog);
            if (moduleCode == null || operation == null) {
                return;
            }
            // 只记写请求；GET 不记，数据库 CHECK 也只允许这四种方法。
            if (httpMethod == null || !WRITE_METHODS.contains(httpMethod)) {
                return;
            }

            String targetType = blankToNull(operationLog.targetType());
            Long targetId = targetType == null ? null : resolveTargetId(joinPoint, operationLog, result);
            if (targetType != null) {
                targetType = truncate(targetType, TARGET_TYPE_MAX_LENGTH);
            }

            long elapsedMillis = (System.nanoTime() - startedAtNanos) / 1_000_000L;
            int durationMs = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, elapsedMillis));

            writer.write(new OperationLogRecord(
                    operatorId,
                    moduleCode,
                    operation,
                    targetType,
                    targetId,
                    httpMethod,
                    requestUri == null ? "" : requestUri,
                    clientIp == null ? "unknown" : clientIp,
                    success,
                    errorCode,
                    durationMs,
                    LocalDateTime.now(clock)));
        } catch (RuntimeException ex) {
            // 切面自身的任何问题都不能改变业务结果（BR-OPLOG-004）
            log.error("操作日志采集失败（业务已返回，忽略）：operation={}", operationLog.operation(), ex);
        }
    }

    /** 注解里的模块必须是 {@code OplogModule} 的取值；写错字属于代码缺陷，记日志并跳过。 */
    private String validatedModule(OperationLog operationLog) {
        try {
            return OplogModule.from(operationLog.module()).code();
        } catch (IllegalArgumentException ex) {
            log.error("{} 的 @OperationLog.module 非法：{}", operationLog.operation(), operationLog.module());
            return null;
        }
    }

    /** 注解里的操作类型必须匹配数据库 CHECK；写错字属于代码缺陷，记日志并跳过。 */
    private String validatedOperation(OperationLog operationLog) {
        String operation = operationLog.operation();
        if (operation == null || !OPERATION_PATTERN.matcher(operation).matches()
                || operation.length() > OPERATION_MAX_LENGTH) {
            log.error("{}#{} 的 @OperationLog.operation 非法：{}",
                    operationLog.module(), operationLog.operation(), operation);
            return null;
        }
        return operation;
    }

    /**
     * 目标 ID：用 SpEL 从方法参数取值（如 {@code "#id"}）。批量操作不填。
     *
     * <p>求值失败或结果不是正整数时按 {@code null} 处理：{@code target_id} 可空，
     * 不能因为注解里的表达式写错就让业务请求失败。
     */
    // targetId 是 SpEL，写错就按 null 记，不抛给业务。
    private Long resolveTargetId(ProceedingJoinPoint joinPoint, OperationLog operationLog, Object result) {
        String expressionText = operationLog.targetId();
        if (expressionText == null || expressionText.isBlank()) {
            return null;
        }
        try {
            MethodSignature signature = (MethodSignature) joinPoint.getSignature();
            Method method = signature.getMethod();
            EvaluationContext context = new MethodBasedEvaluationContext(
                    joinPoint.getTarget(), method, joinPoint.getArgs(), parameterNameDiscoverer);
            context.setVariable("result", result);
            Expression expression = expressionParser.parseExpression(expressionText);
            Object value = expression.getValue(context);
            if (value instanceof Number number && number.longValue() > 0) {
                return number.longValue();
            }
            if (value instanceof String text && !text.isBlank()) {
                long parsed = Long.parseLong(text.trim());
                return parsed > 0 ? parsed : null;
            }
            return null;
        } catch (RuntimeException ex) {
            log.warn("无法解析 @OperationLog.targetId={}，按 null 记录：{}", expressionText, ex.getMessage());
            return null;
        }
    }

    /**
     * 登录成功的操作人：{@code ApiResponse.data.user.id}。
     * 只对 {@code module=AUTH, operation=LOGIN} 生效，避免把注册返回的用户误当成操作人。
     */
    // 登录成功时操作人从返回的 user.id 拿；登录失败本来就没有操作人。
    private Long loginOperatorId(OperationLog operationLog, Object result) {
        if (!"AUTH".equalsIgnoreCase(operationLog.module())
                || operationLog.operation() == null
                || !operationLog.operation().startsWith("LOGIN")) {
            return null;
        }
        Object data = invokeNoArg(result, "data");
        if (data == null) {
            data = result;
        }
        Object user = invokeNoArg(data, "user");
        if (user != null) {
            data = user;
        }
        Object id = invokeNoArg(data, "id");
        return id instanceof Number number ? number.longValue() : null;
    }

    private Object invokeNoArg(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            return target.getClass().getMethod(methodName).invoke(target);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    // 业务异常用统一错误码，其它异常统一记 50000。
    private Integer errorCodeOf(Throwable failure) {
        if (failure instanceof ApiException apiException) {
            return apiException.getErrorCode().code();
        }
        return com.cmsteamwork.cms.common.ErrorCode.INTERNAL_ERROR.code();
    }

    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    /** 反向代理后取第一个地址；没有代理头时取直连地址。 */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return comma > 0 ? forwarded.substring(0, comma).trim() : forwarded.trim();
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
