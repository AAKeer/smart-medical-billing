package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.api.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pharmacy")
@PreAuthorize("hasRole('PHARMACIST')")
@RequiredArgsConstructor
public class PharmacyController {
    private final PharmacyServiceImpl pharmacy;

    public record RejectRequest(@NotBlank String reason) {}

    @GetMapping("/pending")
    public Result<PageResult<PaidPrescriptionVO>> pending(@Valid @ModelAttribute PageQuery query,
                                                         @RequestParam(required = false) String keyword) {
        return Result.ok(pharmacy.pending(query, keyword));
    }

    @PostMapping("/{rxId}/dispense")
    @AntiRepeat(biz = "pharmacy_dispense", key = "#rxId")
    public Result<Void> dispense(@PathVariable Long rxId) {
        pharmacy.dispense(rxId, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    @PostMapping("/{rxId}/reject")
    @AntiRepeat(biz = "pharmacy_reject", key = "#rxId")
    public Result<Void> reject(@PathVariable Long rxId, @Valid @RequestBody RejectRequest request) {
        pharmacy.reject(rxId, SecurityContextUtil.getCurrentEmpId(), request.reason());
        return Result.ok();
    }
}
