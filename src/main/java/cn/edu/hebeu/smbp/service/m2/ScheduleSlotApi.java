package cn.edu.hebeu.smbp.service.m2;
import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;

/**
 * INT-M2-01：排班号源扣减/回补与医生出诊校验契约（M2 -> M3 / M1）。
 */
public interface ScheduleSlotApi {

    ScheduleSlotSnapshot getScheduleSnapshot(Long scheduleId);

    /**
     * 校验当前时间早于排班时段结束时间、排班为出诊状态(1)且余号 > 0 后原子扣减 1 个号源。
     */
    void deductSlot(Long scheduleId);

    /**
     * 条件回补 1 个号源（remaining_slots < total_slots）。
     */
    void releaseSlot(Long scheduleId);

    /**
     * 供 M1 单向调用（允许 M2 只读联查 registration 表）：
     * 当医生存在 status=1 且时段结束时间晚于当前时间的出诊排班，或关联存在 status IN (0, 1) 的未完结挂号时返回 true。
     */
    boolean hasActiveSchedule(Long doctorEmpId);
}
