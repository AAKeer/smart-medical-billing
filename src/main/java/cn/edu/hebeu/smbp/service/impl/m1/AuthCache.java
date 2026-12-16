package cn.edu.hebeu.smbp.service.impl.m1;

import cn.edu.hebeu.smbp.common.security.AuthCacheUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

import static cn.edu.hebeu.smbp.common.constant.RedisKeys.*;

@Slf4j
@Component
@RequiredArgsConstructor
class AuthCache {
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    void put(AuthCacheUser user) {
        try {
            redis.opsForValue().set(AUTH_USER_PREFIX + user.getUserId(), json.writeValueAsString(user),
                    Duration.ofMinutes(AUTH_USER_TTL_MINUTES));
        } catch (Exception e) {
            log.warn("登录缓存写入失败 userId={} err={}", user.getUserId(), e.getClass().getSimpleName());
        }
    }

    void evictAfterCommit(Long userId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redis.delete(AUTH_USER_PREFIX + userId);
                } catch (RuntimeException e) {
                    log.warn("认证缓存删除失败 userId={} err={}", userId, e.getClass().getSimpleName());
                }
            }
        });
    }
}
