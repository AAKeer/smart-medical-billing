package cn.edu.hebeu.smbp.common.constant;

/**
 * Redis 缓存与防重键模板常量。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    public static final String AUTH_USER_PREFIX = "smbp:auth:user:";
    public static final long AUTH_USER_TTL_MINUTES = 30L;

    public static final String BASE_DEPTS = "smbp:base:depts";
    public static final String BASE_ITEMS = "smbp:base:items";
    public static final String BASE_NOTICES = "smbp:base:notices";
    public static final long BASE_CACHE_TTL_MINUTES = 60L;

    public static final String LOCK_PREFIX = "smbp:lock:";
}
