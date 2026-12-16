package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.entity.Department;
import cn.edu.hebeu.smbp.entity.MedicalItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class BaseDataController {
    private final BaseDataService service;

    public record DepartmentForm(@Size(max = 32) String deptCode, @Size(max = 50) String deptName,
                                 @Min(1) @Max(4) Integer deptType, @Size(max = 50) String leaderName,
                                 @Size(max = 20) String contactPhone, @Min(0) @Max(1) Integer status) {}

    public record ItemForm(@Size(max = 32) String itemCode, @Size(max = 100) String itemName,
                           @Min(1) @Max(3) Integer category, Long deptId,
                           @DecimalMin("0") @DecimalMax("99999999.99") BigDecimal unitPrice,
                           @Min(0) @Max(2) Integer isReimbursable,
                           @DecimalMin("0") @DecimalMax("1") BigDecimal reimburseRatio,
                           @Min(0) @Max(1) Integer status) {}

    @GetMapping("/departments")
    @PreAuthorize("isAuthenticated()")
    public Result<List<Department>> departments() {
        return Result.ok(service.listActiveDepts());
    }

    @GetMapping("/medical-items")
    @PreAuthorize("isAuthenticated()")
    public Result<List<MedicalItem>> items() {
        return Result.ok(service.listActiveItems());
    }

    @PostMapping("/admin/departments")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "dept-create", key = "#req.deptCode()")
    public Result<Long> createDept(@Valid @RequestBody DepartmentForm req) {
        return Result.ok(service.saveDept(null, req));
    }

    @PutMapping("/admin/departments/{deptId}")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "dept-edit", key = "#deptId")
    public Result<Long> editDept(@PathVariable Long deptId, @Valid @RequestBody DepartmentForm req) {
        return Result.ok(service.saveDept(deptId, req));
    }

    @PostMapping("/admin/medical-items")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "item-create", key = "#req.itemCode()")
    public Result<Long> createItem(@Valid @RequestBody ItemForm req) {
        return Result.ok(service.saveItem(null, req));
    }

    @PutMapping("/admin/medical-items/{itemId}")
    @PreAuthorize("hasRole('ADMIN')")
    @AntiRepeat(biz = "item-edit", key = "#itemId")
    public Result<Long> editItem(@PathVariable Long itemId, @Valid @RequestBody ItemForm req) {
        return Result.ok(service.saveItem(itemId, req));
    }
}
