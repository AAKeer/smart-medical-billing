package cn.edu.hebeu.smbp.common.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 业务唯一单号生成器（格式：{PREFIX}{yyMMddHHmmssSSS}{3位序列}，最长不超过 22 位；底层仍由数据库唯一索引兜底）。
 */
public final class BizNoGenerator {

    public static final String REG = "REG";
    public static final String EXAM = "EXAM";
    public static final String RX = "RX";
    public static final String PAY = "PAY";
    public static final String REF = "REF";
    public static final String CARD = "CARD";
    public static final String TXN = "TXN";

    private static final DateTimeFormatter TS_FORMATTER = DateTimeFormatter.ofPattern("yyMMddHHmmssSSS");
    private static final AtomicInteger SEQ = new AtomicInteger(0);

    private BizNoGenerator() {
    }

    public static String nextNo(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("单号前缀不能为空");
        }
        int seq = Math.floorMod(SEQ.getAndIncrement(), 1000);
        return prefix + LocalDateTime.now().format(TS_FORMATTER) + String.format("%03d", seq);
    }
}
