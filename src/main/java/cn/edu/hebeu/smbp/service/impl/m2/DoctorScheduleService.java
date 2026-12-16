package cn.edu.hebeu.smbp.service.impl.m2;

import cn.edu.hebeu.smbp.service.m2.ScheduleSlotApi;
import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.util.TimeSlotUtil;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import cn.edu.hebeu.smbp.mapper.m2.ScheduleReadMapper;
import cn.edu.hebeu.smbp.dto.m2.CreateSchedule;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.ENABLE;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.RegStatus.*;
import static cn.edu.hebeu.smbp.common.constant.BizStatus.ScheduleStatus.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class DoctorScheduleService implements ScheduleSlotApi {
    private final DoctorScheduleMapper schedules;
    private final ScheduleReadMapper reads;
    private final DepartmentMapper departments;
    private final RegistrationMapper registrations;

    /**
     * 方法描述: 查询包含医生和科室名称的排班快照
     * @param scheduleId 排班 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 排班快照
     **/
    @Override
    public ScheduleSlotSnapshot getScheduleSnapshot(Long scheduleId) {
        ScheduleSlotSnapshot result = reads.snapshot(scheduleId);
        if (result == null) throw new BizException(NOT_FOUND);
        return result;
    }

    /**
     * 方法描述: 筛选有余号且时段未结束的出诊排班
     * @param deptId 科室 ID
     * @param workDate 出诊日期
     * @param doctorId 医生员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 可预约排班列表
     **/
    public List<ScheduleSlotSnapshot> available(Long deptId, LocalDate workDate, Long doctorId) {
        var slots = reads.available(deptId, workDate, doctorId, LocalDate.now(), OPEN);
        LocalDateTime now = LocalDateTime.now();
        return slots.stream().filter(s -> !TimeSlotUtil.isSlotExpired(s.getWorkDate(), s.getTimeSlot(), now))
                .toList();
    }

    /**
     * 方法描述: 查询当前医生的全部排班
     * @param empId 当前医生员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 本人排班列表
     **/
    public List<DoctorSchedule> mine(Long empId) {
        return schedules.selectList(new QueryWrapper<DoctorSchedule>().eq("doctor_id", empId)
                .orderByDesc("work_date").orderByAsc("time_slot"));
    }

    /**
     * 方法描述: 检查医生是否仍有有效排班或未完结挂号
     * @param doctorEmpId 医生员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 存在任一情形时返回 true
     **/
    @Override
    public boolean hasActiveSchedule(Long doctorEmpId) {
        var open = schedules.selectList(new QueryWrapper<DoctorSchedule>().select("work_date", "time_slot")
                .eq("doctor_id", doctorEmpId).eq("status", OPEN).ge("work_date", LocalDate.now()));
        LocalDateTime now = LocalDateTime.now();
        return open.stream().anyMatch(s -> !TimeSlotUtil.isSlotExpired(s.getWorkDate(), s.getTimeSlot(), now))
                || reads.hasPending(doctorEmpId, UNPAID, WAIT_VISIT);
    }

    private DoctorSchedule lockSchedule(Long id) {
        DoctorSchedule slot = schedules.selectOne(new QueryWrapper<DoctorSchedule>()
                .eq("schedule_id", id).last("FOR UPDATE"));
        if (slot == null) throw new BizException(NOT_FOUND);
        return slot;
    }

    /**
     * 方法描述: 锁定排班并在出诊时段结束前扣减一个余号
     * @param scheduleId 排班 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductSlot(Long scheduleId) {
        DoctorSchedule slot = lockSchedule(scheduleId);
        if (slot.getStatus() != OPEN || expired(slot)) throw new BizException(BIZ_STATUS_INVALID);
        int rows = schedules.update(null, new UpdateWrapper<DoctorSchedule>()
                .eq("schedule_id", scheduleId).eq("status", OPEN).gt("remaining_slots", 0)
                .setSql("remaining_slots = remaining_slots - 1"));
        if (rows != 1) throw new BizException(RESOURCE_INSUFFICIENT);
    }

    /**
     * 方法描述: 在总号源上限内回补一个余号
     * @param scheduleId 排班 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void releaseSlot(Long scheduleId) {
        int rows = schedules.update(null, new UpdateWrapper<DoctorSchedule>().eq("schedule_id", scheduleId)
                .apply("remaining_slots < total_slots").setSql("remaining_slots = remaining_slots + 1"));
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
    }

    /**
     * 方法描述: 校验医生、科室和时段并初始化排班号源
     * @param req 排班资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新排班 ID
     **/
    @Transactional(rollbackFor = Exception.class)
    public Long createSchedule(CreateSchedule req) {
        DoctorSchedule slot = new DoctorSchedule();
        slot.setDoctorId(req.doctorId());
        slot.setDeptId(req.deptId());
        slot.setWorkDate(req.workDate());
        slot.setTimeSlot(req.timeSlot());
        slot.setRegFee(req.regFee().setScale(2, RoundingMode.HALF_UP));
        slot.setTotalSlots(req.totalSlots());
        slot.setRemainingSlots(req.totalSlots());
        slot.setStatus(OPEN);
        validateOpening(slot);
        // 唯一键 uk_schedule_doc_slot 同时覆盖常规冲突和并发创建。
        try {
            if (schedules.insert(slot) != 1) throw new BizException(CONCURRENT_CONFLICT);
        } catch (DuplicateKeyException ex) {
            throw new BizException(BIZ_ALREADY_EXISTS, "该医生在此时段已有排班");
        }
        return slot.getScheduleId();
    }

    private boolean expired(DoctorSchedule slot) {
        return TimeSlotUtil.isSlotExpired(slot.getWorkDate(), slot.getTimeSlot(), LocalDateTime.now());
    }

    private void validateOpening(DoctorSchedule slot) {
        if (reads.activeDoctor(slot.getDoctorId(), ENABLE, RoleCode.DOCTOR) == null) {
            throw new BizException(BIZ_RULE_INVALID, "医生或关联账号无效");
        }
        Department dept = departments.selectOne(new QueryWrapper<Department>()
                .eq("dept_id", slot.getDeptId()).last("FOR SHARE"));
        if (dept == null || dept.getStatus() != ENABLE) throw new BizException(BIZ_RULE_INVALID, "出诊科室无效");
        if (expired(slot)) throw new BizException(BIZ_STATUS_INVALID);
    }

    /**
     * 方法描述: 按已挂出数重算余号，停诊前检查未完结挂号
     * @param id 排班 ID
     * @param totalSlots 新总号源，空值保留原数
     * @param status 目标状态，空值保留原状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void updateSchedule(Long id, Integer totalSlots, Integer status) {
        if (totalSlots == null && status == null) throw new BizException(PARAM_INVALID);
        DoctorSchedule slot = lockSchedule(id);
        int booked = slot.getTotalSlots() - slot.getRemainingSlots();
        int total = totalSlots == null ? slot.getTotalSlots() : totalSlots;
        if (total < booked) throw new BizException(BIZ_RULE_INVALID, "总号源不能小于已挂出数");
        int next = status == null ? slot.getStatus() : status;
        if (next == CLOSED && registrations.exists(new QueryWrapper<Registration>()
                .eq("schedule_id", id).in("status", UNPAID, WAIT_VISIT))) {
            throw new BizException(BIZ_STATUS_INVALID, "存在未完结挂号，不能停诊");
        }
        if (slot.getStatus() == CLOSED && next == OPEN) validateOpening(slot);
        int rows = schedules.update(null, new UpdateWrapper<DoctorSchedule>()
                .eq("schedule_id", id).eq("status", slot.getStatus())
                .eq("total_slots", slot.getTotalSlots()).eq("remaining_slots", slot.getRemainingSlots())
                .set("total_slots", total).set("remaining_slots", total - booked).set("status", next));
        if (rows != 1) throw new BizException(CONCURRENT_CONFLICT);
    }
}
