package com.cmsteamwork.cms.auth;

import com.cmsteamwork.cms.auth.entity.LoginThrottle;
import com.cmsteamwork.cms.auth.mapper.LoginThrottleMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 登录失败限制（B 负责，SRS §4.1.2、schema.md §4.2）。
 *
 * <p>规则：同一登录名连续 5 次认证失败后锁定 15 分钟；锁定期间<b>即使密码正确也拒绝</b>；
 * 到期自动解除。计数键是<b>规范化登录名</b>，不存在的登录名同样计数——
 * 否则“是否被锁定”本身就泄露了账号是否存在。
 *
 * <p>锁定到期不靠定时任务清理：{@link #isLocked} 每次比较 {@code locked_until} 与当前时间，
 * 过期即视为未锁定，符合“到期自动解除，无需人工干预”。
 */
@Service
public class LoginThrottleService {

    private final LoginThrottleMapper loginThrottleMapper;
    private final Clock clock;
    private final int maxFailures;
    private final int lockMinutes;

    public LoginThrottleService(LoginThrottleMapper loginThrottleMapper,
                                Clock clock,
                                @Value("${cms.login.max-failures:5}") int maxFailures,
                                @Value("${cms.login.lock-minutes:15}") int lockMinutes) {
        this.loginThrottleMapper = loginThrottleMapper;
        this.clock = clock;
        this.maxFailures = maxFailures;
        this.lockMinutes = lockMinutes;
    }

    /** 当前是否处于锁定期。锁定期内直接按普通登录失败响应，不计数、不校验密码。 */
    public boolean isLocked(String normalizedUsername) {
        LoginThrottle row = loginThrottleMapper.selectById(normalizedUsername);
        if (row == null || row.getLockedUntil() == null) {
            return false;
        }
        return row.getLockedUntil().isAfter(LocalDateTime.now(clock));
    }

    /** 记录一次失败；到达阈值时在同一条 SQL 里置锁并把计数归零。 */
    public void recordFailure(String normalizedUsername) {
        LocalDateTime lockUntil = LocalDateTime.now(clock).plusMinutes(lockMinutes);
        loginThrottleMapper.registerFailure(normalizedUsername, maxFailures, lockUntil);
    }

    /** 登录成功即清除该登录名的失败计数（连续失败语义，不累计）。 */
    public void clear(String normalizedUsername) {
        loginThrottleMapper.deleteById(normalizedUsername);
    }
}
