package com.cmsteamwork.cms.auth;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * CSRF 令牌的生成与比较（B 负责，architecture.md §5.1 CSRF 条、api-spec §2.2）。
 *
 * <p>令牌有三条硬性要求，都在这里实现：
 * <ul>
 *   <li><b>服务端生成</b>：{@link SecureRandom} 32 字节，Base64URL 编码，客户端不能自己构造；</li>
 *   <li><b>会话绑定</b>：存进 {@code HttpSession}，通过 {@code GET /api/auth/csrf} 的响应体下发，
 *       <b>不</b>写一份可读的 CSRF Cookie（前端只把它放进请求头）；</li>
 *   <li><b>恒定时间比较</b>：用 {@link MessageDigest#isEqual}，不用 {@code String.equals}，
 *       避免按字节提前返回造成的时序侧信道。</li>
 * </ul>
 */
@Component
public class CsrfTokenService {

    private static final int TOKEN_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    public String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** 期望值（会话中）与请求头携带值比较；任一为空即失败。 */
    public boolean matches(String expectedInSession, String providedInHeader) {
        if (expectedInSession == null || providedInHeader == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expectedInSession.getBytes(StandardCharsets.UTF_8),
                providedInHeader.getBytes(StandardCharsets.UTF_8));
    }
}
