package com.cmsteamwork.cms.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cmsteamwork.cms.auth.entity.LoginThrottle;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/**
 * 登录失败计数 Mapper（<b>表所有者 B</b>，schema.md §4.2）。
 *
 * <p>失败累加必须是一次<b>原子</b> UPSERT：先 SELECT 再 UPDATE 会让并发登录尝试互相覆盖，
 * 5 次锁定的闸门就形同虚设。
 *
 * <p>SQL 里两个赋值严格按 MySQL 的“从左到右求值”写：
 * <ol>
 *   <li>先算 {@code locked_until}，用的是这次更新<b>之前</b>的 {@code consecutive_failures}；</li>
 *   <li>再算 {@code consecutive_failures}，到 5 次时归零（库里 CHECK 约束是 0～4，
 *       表里永远不会出现 5）。</li>
 * </ol>
 */
@Mapper
public interface LoginThrottleMapper extends BaseMapper<LoginThrottle> {

    @Insert("""
            INSERT INTO login_throttle (username, consecutive_failures, locked_until)
            VALUES (#{username}, 1, NULL)
            ON DUPLICATE KEY UPDATE
              locked_until = IF(consecutive_failures + 1 >= #{maxFailures}, #{lockUntil}, locked_until),
              consecutive_failures = IF(consecutive_failures + 1 >= #{maxFailures}, 0, consecutive_failures + 1)
            """)
    int registerFailure(@Param("username") String username,
                        @Param("maxFailures") int maxFailures,
                        @Param("lockUntil") LocalDateTime lockUntil);
}
