package cn.edu.hebeu.smbp.controller.m3;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.dto.m3.PatientRequests.*;
import cn.edu.hebeu.smbp.dto.m3.PatientQuery;
import cn.edu.hebeu.smbp.service.impl.m3.PatientService;
import cn.edu.hebeu.smbp.vo.m3.PatientVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.edu.hebeu.smbp.common.security.SecurityContextUtil.*;

@RestController
@RequestMapping("/api/v1/patients")
@RequiredArgsConstructor
public class PatientController {

    private final PatientService service;

    /**
     * 方法描述: 自助注册
     * @param req 注册资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 自助注册结果
     **/
    @PostMapping("/register")
    @AntiRepeat(biz = "patients-register", key = "#req.idCard")
    public Result<Long> register(@Validated(OnCreate.class) @RequestBody Register req) {
        return Result.ok(service.register(req));
    }

    /**
     * 方法描述: 窗口建档
     * @param req 建档资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 窗口建档结果
     **/
    @PostMapping
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "patients-create", key = "#req.idCard")
    public Result<Long> create(@Validated(OnCreate.class) @RequestBody Create req) {
        return Result.ok(service.create(req));
    }

    /**
     * 方法描述: 窗口检索患者
     * @param query 筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 窗口检索患者结果
     **/
    @GetMapping
    @PreAuthorize("hasRole('CASHIER')")
    public Result<PageResult<PatientVO>> search(@Valid PatientQuery query) {
        return Result.ok(service.search(query));
    }

    /**
     * 方法描述: 查看患者详情
     * @param patientId 患者编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 查看患者详情结果
     **/
    @GetMapping("/{patientId}")
    @PreAuthorize("hasRole('CASHIER')")
    public Result<PatientVO> detail(@PathVariable Long patientId) {
        return Result.ok(service.detail(patientId));
    }

    /**
     * 方法描述: 按提交字段维护患者档案
     * @param patientId 患者编号
     * @param req 档案资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PutMapping("/{patientId}")
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "patients-update", key = "#patientId")
    public Result<Void> update(@PathVariable Long patientId, @Valid @RequestBody Profile req) {
        service.update(patientId, req);
        return Result.ok();
    }

    /**
     * 方法描述: 绑定登录账号
     * @param patientId 患者编号
     * @param req 账号资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PostMapping("/{patientId}/bind-account")
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "patients-bind", key = "#patientId")
    public Result<Void> bind(@PathVariable Long patientId, @Valid @RequestBody Account req) {
        service.bind(patientId, req);
        return Result.ok();
    }

    /**
     * 方法描述: 查询本人档案
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 查询本人档案结果
     **/
    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public Result<PatientVO> me() {
        return Result.ok(service.detail(getCurrentPatientId()));
    }

    /**
     * 方法描述: 修改本人手机号
     * @param req 联系信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作结果
     **/
    @PutMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    @AntiRepeat(biz = "patients-contact", key = "#req.phone()")
    public Result<Void> contact(@Valid @RequestBody Contact req) {
        service.contact(getCurrentPatientId(), req.phone());
        return Result.ok();
    }
}
