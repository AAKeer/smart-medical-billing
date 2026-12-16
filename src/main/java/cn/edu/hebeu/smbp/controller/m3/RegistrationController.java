package cn.edu.hebeu.smbp.controller.m3;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.dto.m3.RegistrationRequests.*;
import cn.edu.hebeu.smbp.dto.m3.RegistrationQuery;
import cn.edu.hebeu.smbp.service.impl.m3.RegistrationService;
import cn.edu.hebeu.smbp.vo.m3.RegistrationVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static cn.edu.hebeu.smbp.common.security.SecurityContextUtil.*;

@RestController
@RequestMapping("/api/v1/registrations")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService service;

    /**
     * 方法描述: 在线预约
     * @param req 预约排班
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 在线预约结果
     **/
    @PostMapping("/online")
    @PreAuthorize("hasRole('PATIENT')")
    @AntiRepeat(biz = "registrations-online", key = "#req.scheduleId()")
    public Result<Long> online(@Valid @RequestBody Online req) {
        return Result.ok(service.book(getCurrentPatientId(), req.scheduleId(), null));
    }

    /**
     * 方法描述: 窗口挂号
     * @param req 患者和排班
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 窗口挂号结果
     **/
    @PostMapping("/window")
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "registrations-window", key = "#req.patientId() + ':' + #req.scheduleId()")
    public Result<Long> window(@Valid @RequestBody Window req) {
        return Result.ok(service.book(req.patientId(), req.scheduleId(), getCurrentEmpId()));
    }

    /**
     * 方法描述: 查询本人挂号记录
     * @param query 查询条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 查询本人挂号记录结果
     **/
    @GetMapping("/my")
    @PreAuthorize("hasRole('PATIENT')")
    public Result<PageResult<RegistrationVO>> my(@Valid RegistrationQuery query) {
        return Result.ok(service.search(query));
    }

    /**
     * 方法描述: 查询挂号记录或医生候诊队列
     * @param query 查询条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 查询挂号记录或医生候诊队列结果
     **/
    @GetMapping
    @PreAuthorize("hasAnyRole('CASHIER','DOCTOR','ADMIN')")
    public Result<PageResult<RegistrationVO>> list(@Valid RegistrationQuery query) {
        return Result.ok(service.search(query));
    }

    /**
     * 方法描述: 办理退号
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PostMapping("/{regId}/cancel")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER')")
    @AntiRepeat(biz = "registrations-cancel", key = "#regId")
    public Result<Void> cancel(@PathVariable Long regId) {
        service.cancel(regId);
        return Result.ok();
    }

    /**
     * 方法描述: 更换排班
     * @param regId 挂号编号
     * @param req 目标排班
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PostMapping("/{regId}/reschedule")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER')")
    @AntiRepeat(biz = "registrations-reschedule", key = "#regId")
    public Result<Void> reschedule(@PathVariable Long regId, @Valid @RequestBody Reschedule req) {
        service.reschedule(regId, req.targetScheduleId());
        return Result.ok();
    }

    /**
     * 方法描述: 标记爽约
     * @param regId 挂号编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PostMapping("/{regId}/no-show")
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "registrations-noShow", key = "#regId")
    public Result<Void> noShow(@PathVariable Long regId) {
        service.noShow(regId);
        return Result.ok();
    }
}
