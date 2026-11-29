package com.cmsteamwork.cms.auth;

import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

/**
 * 支持 SRS §4.1.1 的完整 Unicode 密码，并兼容已有账号和 V2 管理员种子。
 */
public final class CmsPasswordEncoder implements PasswordEncoder {

    private static final int STRENGTH = 10;
    private static final int MAX_BCRYPT_BYTES = 72;
    private static final int BCRYPT_HASH_LENGTH = 60;
    private static final int BCRYPT_SALT_LENGTH = 29;
    private static final String BCRYPT_PREFIX = "$2a$";
    // 用等长标记区分新旧格式，保持 user.password_hash 的 CHAR(60)。
    private static final String SALTED_SHA384_PREFIX = "$s1$";

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(STRENGTH);

    @Override
    public String encode(CharSequence rawPassword) {
        String salt = BCrypt.gensalt(STRENGTH);
        String encoded = BCrypt.hashpw(prehash(rawPassword, salt), salt);
        return SALTED_SHA384_PREFIX + encoded.substring(BCRYPT_PREFIX.length());
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (encodedPassword == null || encodedPassword.length() != BCRYPT_HASH_LENGTH) {
            return false;
        }
        if (encodedPassword.startsWith(SALTED_SHA384_PREFIX)) {
            String encodedBcrypt = BCRYPT_PREFIX + encodedPassword.substring(SALTED_SHA384_PREFIX.length());
            String salt = encodedBcrypt.substring(0, BCRYPT_SALT_LENGTH);
            return bcrypt.matches(prehash(rawPassword, salt), encodedBcrypt);
        }

        // 旧格式只能代表最多 72 个 UTF-8 字节。超长输入仍执行一次比较，结果一律为失败。
        boolean fitsLegacyFormat = rawPassword.toString().getBytes(StandardCharsets.UTF_8).length <= MAX_BCRYPT_BYTES;
        boolean matches = bcrypt.matches(fitsLegacyFormat ? rawPassword : "invalid legacy input", encodedPassword);
        return fitsLegacyFormat && matches;
    }

    private static String prehash(CharSequence rawPassword, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-384");
            digest.update(salt.getBytes(StandardCharsets.US_ASCII));
            byte[] hash = digest.digest(rawPassword.toString().getBytes(StandardCharsets.UTF_8));
            // 与同一条记录的随机盐绑定。Base64 结果为 64 个 ASCII 字节，可完整交给 BCrypt。
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-384 is unavailable", ex);
        }
    }
}
