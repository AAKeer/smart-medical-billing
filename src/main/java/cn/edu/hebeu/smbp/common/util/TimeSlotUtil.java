package cn.edu.hebeu.smbp.common.util;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 医生排班时段截止时间与挂号支付截止时间计算工具。
 */
public final class TimeSlotUtil {

    public static final int SLOT_MORNING = 1;
    public static final int SLOT_AFTERNOON = 2;
    public static final int SLOT_EVENING = 3;

    private static final LocalTime MORNING_END = LocalTime.of(12, 0, 0);
    private static final LocalTime AFTERNOON_END = LocalTime.of(18, 0, 0);
    private static final LocalTime EVENING_END = LocalTime.of(22, 0, 0);
    private static final long PAY_HOLD_MINUTES = 15L;

    private TimeSlotUtil() {
    }

    public static LocalDateTime getSlotEndTime(LocalDate workDate, int timeSlot) {
        if (workDate == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "出诊日期不能为空");
        }
        LocalTime endTime = switch (timeSlot) {
            case SLOT_MORNING -> MORNING_END;
            case SLOT_AFTERNOON -> AFTERNOON_END;
            case SLOT_EVENING -> EVENING_END;
            default -> throw new BizException(ErrorCode.PARAM_INVALID, "非法的出诊时段: " + timeSlot);
        };
        return LocalDateTime.of(workDate, endTime);
    }

    public static boolean isSlotExpired(LocalDate workDate, int timeSlot, LocalDateTime now) {
        LocalDateTime current = (now == null) ? LocalDateTime.now() : now;
        return !current.isBefore(getSlotEndTime(workDate, timeSlot));
    }

    /**
     * 挂号缴费截止时间 = min(当前时间 + 15 分钟, 排班时段结束时间)。
     */
    public static LocalDateTime calcPayExpireAt(LocalDate workDate, int timeSlot, LocalDateTime now) {
        LocalDateTime current = (now == null) ? LocalDateTime.now() : now;
        LocalDateTime slotEnd = getSlotEndTime(workDate, timeSlot);
        LocalDateTime fifteenMinutesLater = current.plusMinutes(PAY_HOLD_MINUTES);
        return fifteenMinutesLater.isBefore(slotEnd) ? fifteenMinutesLater : slotEnd;
    }
}
