package cn.edu.hebeu.smbp.controller.m2;

import cn.edu.hebeu.smbp.dto.m2.CreateSchedule;
import cn.edu.hebeu.smbp.dto.m2.UpdateSchedule;
import cn.edu.hebeu.smbp.service.impl.m2.DoctorScheduleService;

import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.entity.DoctorSchedule;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;


@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ScheduleController {
    private final DoctorScheduleService service;


    /**
     * 方法描述: 按科室、日期和医生查询可预约排班
     * @param deptId 科室 ID
     * @param workDate 出诊日期
     * @param doctorId 医生员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 可预约排班列表
     **/
    @GetMapping("/schedules/available")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER','DOCTOR','ADMIN')")
    public Result<List<ScheduleSlotSnapshot>> available(
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate workDate,
            @RequestParam(required = false) Long doctorId) {
        return Result.ok(service.available(deptId, workDate, doctorId));
    }

    /**
     * 方法描述: 查询当前登录医生的本人排班
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 本人排班列表
     **/
    @GetMapping("/schedules/my")
    @PreAuthorize("hasRole('DOCTOR')")
    public Result<List<DoctorSchedule>> mine() {
        return Result.ok(service.mine(SecurityContextUtil.getCurrentEmpId()));
    }

    /**
     * 方法描述: 新增医生排班
     * @param req 排班资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新排班 ID
     **/
    @PostMapping("/admin/schedules")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "schedule-create", key = "#req.doctorId() + ':' + #req.workDate() + ':' + #req.timeSlot()")
    public Result<Long> create(@Valid @RequestBody CreateSchedule req) {
        return Result.ok(service.createSchedule(req));
    }

    /**
     * 方法描述: 调整总号源或出诊状态
     * @param scheduleId 排班 ID
     * @param req 号源或状态变更内容
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 排班变更结果
     **/
    @PutMapping("/admin/schedules/{scheduleId}")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "schedule-edit", key = "#scheduleId")
    public Result<Void> edit(@PathVariable Long scheduleId, @Valid @RequestBody UpdateSchedule req) {
        service.updateSchedule(scheduleId, req.totalSlots(), req.status());
        return Result.ok();
    }
}
