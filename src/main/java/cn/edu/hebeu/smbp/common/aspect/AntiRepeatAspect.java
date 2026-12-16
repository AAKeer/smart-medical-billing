package cn.edu.hebeu.smbp.common.aspect;

import cn.edu.hebeu.smbp.common.constant.RedisKeys;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.security.LoginUser;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;

/**
 * 5 秒防重切面：撞键抛 1005，Redis 异常时记 WARN 放行（日志不打印原始敏感参数值）并由数据库唯一约束兜底。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class AntiRepeatAspect {

    private static final ExpressionParser PARSER = new SpelExpressionParser();
    private static final ParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    private final StringRedisTemplate stringRedisTemplate;

    @Around("@annotation(antiRepeat)")
    public Object around(ProceedingJoinPoint joinPoint, AntiRepeat antiRepeat) throws Throwable {
        LoginUser user = SecurityContextUtil.getCurrentUserOrNull();
        String userPart = (user != null && user.getUserId() != null) ? String.valueOf(user.getUserId()) : "anon";
        String bizKey = resolveBizKey(joinPoint, antiRepeat.key());
        String lockKey = RedisKeys.LOCK_PREFIX + antiRepeat.biz() + ":" + userPart + ":" + bizKey;
        try {
            Boolean success = stringRedisTemplate.opsForValue()
                    .setIfAbsent(lockKey, "1", Duration.ofSeconds(Math.max(antiRepeat.ttlSeconds(), 1)));
            if (Boolean.FALSE.equals(success)) {
                throw new BizException(ErrorCode.DUPLICATE_CONFLICT, "操作过于频繁，请勿重复提交");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Redis 防重服务异常，降级放行（由数据库约束兜底）: biz={}, user={}, digest={}, err={}",
                    antiRepeat.biz(), userPart, sha256Short(bizKey), ex.getClass().getSimpleName());
        }
        return joinPoint.proceed();
    }

    private String resolveBizKey(ProceedingJoinPoint joinPoint, String spel) {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        Object[] args = joinPoint.getArgs();
        if (spel != null && !spel.isBlank()) {
            try {
                EvaluationContext ctx = new StandardEvaluationContext();
                String[] paramNames = NAME_DISCOVERER.getParameterNames(method);
                if (paramNames != null) {
                    for (int i = 0; i < paramNames.length && i < args.length; i++) {
                        ctx.setVariable(paramNames[i], args[i]);
                    }
                }
                Object val = PARSER.parseExpression(spel).getValue(ctx);
                if (val != null) {
                    return sha256Short(String.valueOf(val));
                }
            } catch (Exception ex) {
                log.warn("解析 @AntiRepeat SpEL 失败，回退参数摘要: bizMethod={}, err={}",
                        method.getName(), ex.getClass().getSimpleName());
            }
        }
        return sha256Short(method.getDeclaringClass().getSimpleName() + "#" + method.getName() + ":" + Arrays.deepToString(args));
    }

    private String sha256Short(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 16);
        } catch (Exception e) {
            return String.valueOf(raw.hashCode());
        }
    }
}
