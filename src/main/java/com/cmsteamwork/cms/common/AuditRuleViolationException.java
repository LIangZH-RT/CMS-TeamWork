package com.cmsteamwork.cms.common;

/**
 * 留痕字段规则被违反（AUD-01～AUD-08，schema §6.2）。
 *
 * <p>这些规则保护的是<b>调用方代码写错</b>，不是用户输入错误：用户输入错误在请求校验阶段
 * 就以 {@code 400 40010/40011/40012} 返回，到不了这里。违反时由 {@link GlobalExceptionHandler}
 * 记录规则编号，整个事务回滚，对外返回 {@code 500 50000}（api-spec §3.3、SRS §5.6）。
 *
 * <p>放在 {@code common} 而不是 {@code audit}：捕获它的全局异常处理在 {@code common}，
 * 而 {@code common} 不得依赖任何业务包（AGENTS.md §4、architecture.md §3.1）。
 */
public class AuditRuleViolationException extends RuntimeException {

    private final String ruleCode;

    public AuditRuleViolationException(String ruleCode, String message) {
        super("[" + ruleCode + "] " + message);
        this.ruleCode = ruleCode;
    }

    /** 被违反的规则编号（{@code AUD-01}～{@code AUD-08}），用于日志定位。 */
    public String ruleCode() {
        return ruleCode;
    }
}
