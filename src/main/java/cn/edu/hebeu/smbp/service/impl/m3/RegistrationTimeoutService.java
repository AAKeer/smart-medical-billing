package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.service.impl.m3.RegistrationApiService.transition;

@Service
@RequiredArgsConstructor
public class RegistrationTimeoutService {
    private final RegistrationMapper registrations;
    private final ScheduleSlotApi slots;

    /**
     * 方法描述: 原子取消仍属于扫描排班且已超时的待缴挂号并回补号源
     * @param regId 挂号编号
     * @param scheduleId 扫描时排班编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void expire(Long regId, Long scheduleId) {
        int changed = registrations.update(null, transition(regId, UNPAID, CANCELLED)
                .eq("schedule_id", scheduleId).apply("pay_expire_at <= NOW()"));
        if (changed == 1) slots.releaseSlot(scheduleId);
    }
}
