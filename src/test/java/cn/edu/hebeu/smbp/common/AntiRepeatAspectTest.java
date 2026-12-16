package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.aspect.AntiRepeatAspect;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AntiRepeatAspectTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private DemoService proxy;

    static class DemoService {
        @AntiRepeat(biz = "reg", key = "#regId", ttlSeconds = 5)
        public String submit(Long regId) {
            return "OK:" + regId;
        }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        AspectJProxyFactory factory = new AspectJProxyFactory(new DemoService());
        factory.addAspect(new AntiRepeatAspect(redisTemplate));
        proxy = factory.getProxy();
    }

    @Test
    void allowsFirstRequestAndRejectsDuplicateWith1005() {
        when(valueOps.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(Boolean.TRUE);
        assertEquals("OK:10", proxy.submit(10L));

        when(valueOps.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(Boolean.FALSE);
        BizException ex = assertThrows(BizException.class, () -> proxy.submit(10L));
        assertEquals(ErrorCode.DUPLICATE_CONFLICT, ex.getErrorCode());
    }

    @Test
    void degradesGracefullyWhenRedisUnavailable() {
        when(valueOps.setIfAbsent(anyString(), eq("1"), any(Duration.class)))
                .thenThrow(new RedisConnectionFailureException("redis down"));
        assertEquals("OK:20", proxy.submit(20L));
    }
}
