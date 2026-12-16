package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.entity.Employee;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class EmployeeController {
    private final EmployeeService service;

    @Getter @Setter
    public static class EmployeeQuery extends PageQuery {
        private String keyword;
        private Long deptId;
        @Min(0) @Max(1) private Integer status;
    }

    interface OnCreate extends Default {}

    @Getter @Setter
    public static class EmployeeForm {
        @NotBlank(groups = OnCreate.class) @Size(max = 50) private String fullName;
        @NotNull(groups = OnCreate.class) private Long deptId;
        @NotNull(groups = OnCreate.class) @Min(0) @Max(2) private Integer gender;
        @NotBlank(groups = OnCreate.class) @Size(max = 20) private String phone;
        @Size(max = 50) private String title;
    }

    @Getter @Setter
    public static class CreateEmployee extends EmployeeForm {
        @NotBlank @Size(max = 32) private String empNo;
        @NotBlank @Size(max = 50) private String username;
        @NotBlank private String password;
        @NotBlank private String roleCode;
    }

    public record StatusReq(@NotNull @Min(0) @Max(1) Integer status) {}
    public record RoleReq(@NotBlank String roleCode) {}
    public record EmployeeVO(Long empId, Long userId, String empNo, Long deptId, String fullName,
                             Integer gender, String phone, String title, Integer status) {
        static EmployeeVO from(Employee emp) {
            return new EmployeeVO(emp.getEmpId(), emp.getUserId(), emp.getEmpNo(), emp.getDeptId(),
                    DesensitizeUtil.maskName(emp.getFullName()), emp.getGender(),
                    DesensitizeUtil.maskPhone(emp.getPhone()), emp.getTitle(), emp.getStatus());
        }
    }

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
