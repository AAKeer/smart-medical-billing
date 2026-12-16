package cn.edu.hebeu.smbp.common.aspect;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 写操作短时防重提交注解（基于 Redis SET NX EX）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AntiRepeat {

    /** 业务标识（如 reg_online, billing_settle） */
    String biz();

    /** 可选 SpEL 业务键表达式（如 #regId 或 #req.scheduleId） */
    String key() default "";

    /** 锁定秒数，默认 5 秒 */
    int ttlSeconds() default 5;
}
