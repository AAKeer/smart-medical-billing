package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.entity.Employee;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.security.access.prepost.PreAuthorize;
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

    @Getter @Setter
    public static class EmployeeForm {
        @NotBlank @Size(max = 50) private String fullName;
        @NotNull private Long deptId;
        @NotNull @Min(0) @Max(2) private Integer gender;
        @NotBlank @Size(max = 20) private String phone;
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

    @GetMapping("/employees")
    public Result<PageResult<EmployeeVO>> employees(@Valid EmployeeQuery query) {
        return Result.ok(service.list(query));
    }

    @PostMapping("/employees")
    @AntiRepeat(biz = "employee-create", key = "#req.empNo")
    public Result<EmployeeVO> create(@Valid @RequestBody CreateEmployee req) {
        return Result.ok(service.createEmployee(req));
    }

    @PutMapping("/employees/{empId}")
    @AntiRepeat(biz = "employee-edit", key = "#empId")
    public Result<EmployeeVO> edit(@PathVariable Long empId, @Valid @RequestBody EmployeeForm req) {
        return Result.ok(service.updateEmployee(empId, req));
    }

    @PutMapping("/employees/{empId}/status")
    @AntiRepeat(biz = "employee-status", key = "#empId")
    public Result<Void> employeeStatus(@PathVariable Long empId, @Valid @RequestBody StatusReq req) {
        service.updateEmpStatus(empId, req.status());
        return Result.ok();
    }

    @PutMapping("/users/{userId}/status")
    @AntiRepeat(biz = "user-status", key = "#userId")
    public Result<Void> userStatus(@PathVariable Long userId, @Valid @RequestBody StatusReq req) {
        service.updateUserStatus(userId, req.status());
        return Result.ok();
    }

    @PutMapping("/users/{userId}/role")
    @AntiRepeat(biz = "user-role", key = "#userId")
    public Result<Void> role(@PathVariable Long userId, @Valid @RequestBody RoleReq req) {
        service.assignRole(userId, req.roleCode());
        return Result.ok();
    }
}
