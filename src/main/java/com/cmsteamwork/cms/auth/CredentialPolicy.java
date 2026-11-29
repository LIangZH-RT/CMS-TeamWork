package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.common.ApiException;
import com.cmsteamwork.cms.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 登录名与密码的规范化 / 校验（B 负责，SRS §4.1.1、api-spec §5.2～§5.3）。
 *
 * <p>注册、登录、管理员初始化<b>共用同一套规则</b>，所以规则只写在这里一处：
 * 如果注册用一套、登录用另一套，就会出现“能注册但登不进”或“大小写不同算两个账号”的缺陷。
 *
 * <p>规则逐条对应 SRS §4.1.1：
 * <ul>
 *   <li>登录名先<b>去首尾空白</b>，再校验 3～32 位 ASCII 字母、数字或下划线；</li>
 *   <li>匹配与唯一性判定<b>不区分 ASCII 字母大小写</b> —— 实现方式是统一转小写后存储与比较
 *       （{@code Editor_01} 与 {@code editor_01} 是同一个登录名）；</li>
 *   <li>密码 8～64 个 <b>Unicode 码点</b>，不允许全空白；<b>不去空白、不转大小写、不截断</b>。</li>
 * </ul>
 */
@Component
public class CredentialPolicy {

    /** 先转小写再匹配，所以字符类只写小写。 */
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_]{3,32}$");

    private static final int PASSWORD_MIN_CODE_POINTS = 8;
    private static final int PASSWORD_MAX_CODE_POINTS = 64;

    /** 去首尾空白并转小写（{@link Locale#ROOT}，避免土耳其语 i 之类的大小写陷阱）。 */
    public String normalizeUsername(String rawUsername) {
        if (rawUsername == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        return rawUsername.strip().toLowerCase(Locale.ROOT);
    }

    /** 登录名格式校验；不合法统一 400 USERNAME_INVALID。 */
    public void validateUsername(String normalizedUsername) {
        if (!USERNAME_PATTERN.matcher(normalizedUsername).matches()) {
            throw new ApiException(ErrorCode.USERNAME_INVALID);
        }
    }

    /**
     * 密码校验：按 <b>Unicode 码点</b>计数（不能用 {@code String.length()}，
     * 否则一个 emoji 会被算成 2 个字符），并且不允许全空白。
     */
    public void validatePassword(String password) {
        if (password == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID);
        }
        int codePoints = password.codePointCount(0, password.length());
        if (codePoints < PASSWORD_MIN_CODE_POINTS
                || codePoints > PASSWORD_MAX_CODE_POINTS
                || password.isBlank()
                || !StandardCharsets.UTF_8.newEncoder().canEncode(password)) {
            throw new ApiException(ErrorCode.PASSWORD_INVALID);
        }
    }
}
