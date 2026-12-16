package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.constant.RoleCode;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.entity.MedicineStockLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/medicines")
@PreAuthorize("hasRole('PHARMACIST')")
@RequiredArgsConstructor
public class MedicineController {
    private final MedicineManageServiceImpl manage;
    private final MedicineReadService read;

    @GetMapping
    @PreAuthorize("hasAnyRole('PHARMACIST','DOCTOR')")
    public Result<PageResult<Medicine>> search(@Valid @ModelAttribute MedicineReadService.Search query) {
        return Result.ok(read.search(query, SecurityContextUtil.hasRole(RoleCode.DOCTOR)));
    }

    @PostMapping
    @AntiRepeat(biz = "medicine_create", key = "#form.drugCode")
    public Result<Long> create(@Valid @RequestBody MedicineForm.Create form) {
        return Result.ok(manage.create(form, SecurityContextUtil.getCurrentEmpId()));
    }

    @PutMapping("/{drugId}")
    @AntiRepeat(biz = "medicine_update", key = "#drugId")
    public Result<Void> update(@PathVariable Long drugId, @Valid @RequestBody MedicineForm form) {
        manage.update(drugId, form);
        return Result.ok();
    }

    @PostMapping("/{drugId}/inbound")
    @AntiRepeat(biz = "medicine_inbound", key = "#drugId")
    public Result<Void> inbound(@PathVariable Long drugId, @Valid @RequestBody MedicineForm.Inbound form) {
        manage.inbound(drugId, form, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    @PostMapping("/{drugId}/adjust")
    @AntiRepeat(biz = "medicine_adjust", key = "#drugId")
    public Result<Void> adjust(@PathVariable Long drugId, @Valid @RequestBody MedicineForm.Adjust form) {
        manage.adjust(drugId, form, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    @GetMapping("/warnings")
    public Result<MedicineReadService.Warnings> warnings() {
        return Result.ok(read.warnings());
    }

    @GetMapping("/{drugId}/stock-logs")
    public Result<PageResult<MedicineStockLog>> stockLogs(@PathVariable Long drugId, @Valid @ModelAttribute PageQuery query) {
        return Result.ok(read.stockLogs(drugId, query));
    }
}
