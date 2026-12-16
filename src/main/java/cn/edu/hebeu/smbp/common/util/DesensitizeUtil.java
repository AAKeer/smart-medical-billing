package cn.edu.hebeu.smbp.common.util;

/**
 * 敏感字段脱敏工具类（姓名、手机号、身份证号）。
 */
public final class DesensitizeUtil {

    private DesensitizeUtil() {
    }

    /**
     * 姓名脱敏：2 字保留首字（张*），3 字及以上保留首尾（张*明）。
     */
    public static String maskName(String name) {
        if (name == null || name.isBlank()) {
            return name;
        }
        String trimmed = name.trim();
        int len = trimmed.length();
        if (len == 1) {
            return "*";
        }
        if (len == 2) {
            return trimmed.charAt(0) + "*";
        }
        return trimmed.charAt(0) + "*".repeat(len - 2) + trimmed.charAt(len - 1);
    }

    /**
     * 手机号脱敏：保留前 3 后 4 位（如 138****0000）。
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return phone;
        }
        String trimmed = phone.trim();
        int len = trimmed.length();
        if (len <= 4) {
            return "*".repeat(len);
        }
        if (len <= 7) {
            return trimmed.substring(0, 2) + "*".repeat(len - 4) + trimmed.substring(len - 2);
        }
        return trimmed.substring(0, 3) + "*".repeat(len - 7) + trimmed.substring(len - 4);
    }

    /**
     * 身份证号脱敏：保留前 3 后 4 位（如 110***********1234）。
     */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.isBlank()) {
            return idCard;
        }
        String trimmed = idCard.trim();
        int len = trimmed.length();
        if (len <= 7) {
            return maskPhone(trimmed);
        }
        return trimmed.substring(0, 3) + "*".repeat(len - 7) + trimmed.substring(len - 4);
    }
}
