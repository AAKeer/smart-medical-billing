package cn.edu.hebeu.smbp.controller.m1;

import cn.edu.hebeu.smbp.dto.m1.*;
import cn.edu.hebeu.smbp.service.impl.m1.EmployeeService;
import cn.edu.hebeu.smbp.vo.m1.EmployeeVO;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class EmployeeController {
    private final EmployeeService service;

    /**
     * 方法描述: 分页查询员工档案
     * @param query 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏员工分页结果
     **/
    @GetMapping("/employees")
    public Result<PageResult<EmployeeVO>> employees(@Valid EmployeeQuery query) {
        return Result.ok(service.list(query));
    }

    /**
     * 方法描述: 新增员工及其登录账号
     * @param req 员工与账号资料
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏员工信息
     **/
    @PostMapping("/employees")
    @AntiRepeat(biz = "employee-create", key = "#req.empNo")
    public Result<EmployeeVO> create(@Validated(OnCreate.class) @RequestBody CreateEmployee req) {
        return Result.ok(service.createEmployee(req));
    }

    /**
     * 方法描述: 修改指定员工的部分资料
     * @param empId 员工 ID
     * @param req 待变更字段
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 更新后的脱敏员工信息
     **/
    @PutMapping("/employees/{empId}")
    @AntiRepeat(biz = "employee-edit", key = "#empId")
    public Result<EmployeeVO> edit(@PathVariable Long empId, @Valid @RequestBody EmployeeForm req) {
        return Result.ok(service.updateEmployee(empId, req));
    }

    /**
     * 方法描述: 同步启停员工和关联账号
     * @param empId 员工 ID
     * @param req 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 员工启停结果
     **/
    @PutMapping("/employees/{empId}/status")
    @AntiRepeat(biz = "employee-status", key = "#empId")
    public Result<Void> employeeStatus(@PathVariable Long empId, @Valid @RequestBody StatusReq req) {
        service.updateEmpStatus(empId, req.status());
        return Result.ok();
    }

    /**
     * 方法描述: 独立启停登录账号
     * @param userId 账号 ID
     * @param req 目标状态
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 账号启停结果
     **/
    @PutMapping("/users/{userId}/status")
    @AntiRepeat(biz = "user-status", key = "#userId")
    public Result<Void> userStatus(@PathVariable Long userId, @Valid @RequestBody StatusReq req) {
        service.updateUserStatus(userId, req.status());
        return Result.ok();
    }

    /**
     * 方法描述: 调整员工账号的角色
     * @param userId 账号 ID
     * @param req 目标角色
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 角色变更结果
     **/
    @PutMapping("/users/{userId}/role")
    @AntiRepeat(biz = "user-role", key = "#userId")
    public Result<Void> role(@PathVariable Long userId, @Valid @RequestBody RoleReq req) {
        service.assignRole(userId, req.roleCode());
        return Result.ok();
    }
}
