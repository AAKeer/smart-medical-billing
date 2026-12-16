package cn.edu.hebeu.smbp.service.impl.m2;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import static cn.edu.hebeu.smbp.common.constant.RedisKeys.BASE_CACHE_TTL_MINUTES;

@Slf4j
@Component
@RequiredArgsConstructor
class BaseCache {
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    <T> List<T> list(String key, Class<T> type, Supplier<List<T>> load) {
        try {
            String value = redis.opsForValue().get(key);
            if (value != null) {
                List<T> hits = json.readValue(value, json.getTypeFactory().constructCollectionType(List.class, type));
                if (hits != null) return hits;
            }
        } catch (Exception e) {
            log.warn("基础缓存读取失败 key={} err={}", key, e.getClass().getSimpleName());
        }
        List<T> rows = load.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(rows), Duration.ofMinutes(BASE_CACHE_TTL_MINUTES));
        } catch (Exception e) {
            log.warn("基础缓存写入失败 key={} err={}", key, e.getClass().getSimpleName());
        }
        return rows;
    }

    void evictAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redis.delete(key);
                } catch (RuntimeException e) {
                    log.warn("基础缓存删除失败 key={} err={}", key, e.getClass().getSimpleName());
                }
            }
        });
    }
}
