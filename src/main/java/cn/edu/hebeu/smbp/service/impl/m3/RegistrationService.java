package cn.edu.hebeu.smbp.service.impl.m3;

import cn.edu.hebeu.smbp.common.constant.BizStatus.RegChannel;
import cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.common.util.TimeSlotUtil;
import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationQuery;
import cn.edu.hebeu.smbp.entity.Registration;
import cn.edu.hebeu.smbp.mapper.RegistrationMapper;
import cn.edu.hebeu.smbp.mapper.m3.RegistrationReadMapper;
import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.vo.m3.RegistrationVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.common.security.SecurityContextUtil.*;
import static cn.edu.hebeu.smbp.service.impl.m3.RegistrationApiService.transition;

@Service
@RequiredArgsConstructor
public class RegistrationService {
    private static final List<Integer> CONFLICT_STATUSES = List.of(UNPAID, WAIT_VISIT);
    private final PatientService patients;
    private final RegistrationMapper registrations;
    private final RegistrationReadMapper reads;
    private final ScheduleSlotApi slots;

    /**
     * 方法描述: 锁定患者并办理在线或窗口挂号
     * @param patientId 患者编号
     * @param scheduleId 排班编号
     * @param operatorId 窗口员工编号，线上为空
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 挂号编号
     **/
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long book(Long patientId, Long scheduleId, Long operatorId) {
        patients.lock(patientId);
        Registration reg = new Registration();
        reg.setPatientId(patientId);
        reg.setOperatorId(operatorId);
        reg.setRegChannel(operatorId == null ? RegChannel.ONLINE : RegChannel.WINDOW);
        reg.setStatus(UNPAID);
        reg.setRegNo(BizNoGenerator.nextNo(BizNoGenerator.REG));
        assign(reg, scheduleId);
        registrations.insert(reg);
        return reg.getRegId();
    }

    /**
     * 方法描述: 锁定患者和挂号单，更换排班并重排队号
     * @param regId 挂号编号
     * @param targetScheduleId 目标排班编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void reschedule(Long regId, Long targetScheduleId) {
        // 窗口从原单定位患者，锁患者后重新锁读挂号单，避免用旧状态覆盖结算结果。
        Long patientId = getCurrentPatientForChange(regId);
        patients.lock(patientId);
        Registration reg = editable(regId);
        if (targetScheduleId.equals(reg.getScheduleId())) throw new BizException(BIZ_RULE_INVALID, "请选择其他排班");
        boolean unpaid = reg.getStatus() == UNPAID;
        if (unpaid && !reg.getPayExpireAt().isAfter(LocalDateTime.now())) throw new BizException(BIZ_STATUS_INVALID);
        assign(reg, targetScheduleId);
        UpdateWrapper<Registration> change = new UpdateWrapper<Registration>()
                .eq("reg_id", regId).eq("status", reg.getStatus())
                .set("schedule_id", targetScheduleId).set("queue_no", reg.getQueueNo());
        if (unpaid) {
            change.apply("pay_expire_at > NOW()").set("reg_fee", reg.getRegFee())
                    .set("pay_expire_at", reg.getPayExpireAt());
        }
        if (registrations.update(null, change) != 1) throw new BizException(BIZ_STATUS_INVALID);
    }

    private Long getCurrentPatientForChange(Long regId) {
        if (!hasRole(RoleCode.CASHIER)) return getCurrentPatientId();
        Registration reg = registrations.selectById(regId);
        if (reg == null) throw new BizException(NOT_FOUND);
        return reg.getPatientId();
    }

    private void assign(Registration reg, Long target) {
        ScheduleSlotSnapshot slot = slots.getScheduleSnapshot(target);
        if (slot.getStatus() != ScheduleStatus.OPEN ||
                TimeSlotUtil.isSlotExpired(slot.getWorkDate(), slot.getTimeSlot(), LocalDateTime.now())) {
            throw new BizException(BIZ_STATUS_INVALID);
        }
        if (reads.conflict(reg.getPatientId(), slot.getWorkDate(), slot.getTimeSlot(), reg.getRegId(), CONFLICT_STATUSES)) {
            throw new BizException(BIZ_ALREADY_EXISTS, "该日期时段已有挂号");
        }
        if (slot.getRemainingSlots() <= 0) throw new BizException(RESOURCE_INSUFFICIENT);
        if (reg.getStatus() == WAIT_VISIT && reg.getRegFee().compareTo(slot.getRegFee()) != 0) {
            throw new BizException(BIZ_RULE_INVALID, "挂号费不同，请先退号退费再挂号");
        }

        // M2 的扣减和释放均持有排班行锁至提交，双向改约按排班编号升序操作。
        Long old = reg.getScheduleId();
        if (old != null && old < target) slots.releaseSlot(old);
        slots.deductSlot(target);
        if (old != null && old > target) slots.releaseSlot(old);

        // READ_COMMITTED 在获得排班锁后读到前一笔已提交队号，取消记录也参与排序。
        Registration last = registrations.selectOne(new QueryWrapper<Registration>().select("queue_no")
                .eq("schedule_id", target).orderByDesc("queue_no").last("LIMIT 1"));
        reg.setQueueNo(last == null ? 1 : last.getQueueNo() + 1);
        reg.setScheduleId(target);
        if (reg.getStatus() == UNPAID) {
            reg.setRegFee(slot.getRegFee().setScale(2, RoundingMode.HALF_UP));
            reg.setPayExpireAt(TimeSlotUtil.calcPayExpireAt(slot.getWorkDate(), slot.getTimeSlot(), LocalDateTime.now()));
        }
    }

    private Registration lock(Long regId) {
        Registration reg = registrations.selectOne(new QueryWrapper<Registration>().eq("reg_id", regId).last("FOR UPDATE"));
        if (reg == null) throw new BizException(NOT_FOUND);
        return reg;
    }

    private Registration editable(Long regId) {
        Registration reg = lock(regId);
        if (!hasRole(RoleCode.CASHIER) && !getCurrentPatientId().equals(reg.getPatientId())) {
            throw new BizException(ACCOUNT_DISABLED_OR_FORBIDDEN);
        }
        if (reg.getStatus() != UNPAID && reg.getStatus() != WAIT_VISIT) throw new BizException(BIZ_STATUS_INVALID);
        return reg;
    }

    /**
     * 方法描述: 办理本人或窗口退号并立即释号
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long regId) {
        Registration reg = editable(regId);
        release(reg, reg.getStatus() == UNPAID ? CANCELLED : CANCEL_WAIT_REFUND);
    }

    /**
     * 方法描述: 对时段结束后仍待诊的挂号标记爽约并释号
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void noShow(Long regId) {
        Registration reg = lock(regId);
        if (reg.getStatus() != WAIT_VISIT) throw new BizException(BIZ_STATUS_INVALID);
        ScheduleSlotSnapshot slot = slots.getScheduleSnapshot(reg.getScheduleId());
        if (!TimeSlotUtil.isSlotExpired(slot.getWorkDate(), slot.getTimeSlot(), LocalDateTime.now())) {
            throw new BizException(BIZ_STATUS_INVALID, "出诊时段尚未结束");
        }
        release(reg, NO_SHOW);
    }

    private void release(Registration reg, int next) {
        if (registrations.update(null, transition(reg.getRegId(), reg.getStatus(), next)) != 1) {
            throw new BizException(CONCURRENT_CONFLICT);
        }
        slots.releaseSlot(reg.getScheduleId());
    }

    /**
     * 方法描述: 按照患者或医生归属筛选挂号单并脱敏
     * @param query 查询条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 挂号分页
     **/
    public PageResult<RegistrationVO> search(RegistrationQuery query) {
        boolean queue = hasRole(RoleCode.DOCTOR);
        if (queue) {
            query.setDoctorId(getCurrentEmpId());
            if (query.getStatus() == null
                    || (query.getStatus() != WAIT_VISIT && query.getStatus() != VISITED)) {
                query.setStatus(WAIT_VISIT);
            }
        } else if (hasRole(RoleCode.PATIENT)) {
            query.setPatientId(getCurrentPatientId());
        }
        var page = reads.search(query.toPage(), query, queue);
        for (RegistrationVO row : page.getRecords()) {
            row.setFullName(DesensitizeUtil.maskName(row.getFullName()));
            row.setDoctorName(DesensitizeUtil.maskName(row.getDoctorName()));
        }
        return PageResult.from(page);
    }
}
