package cn.edu.hebeu.smbp.controller.m5;

import cn.edu.hebeu.smbp.dto.m5.RejectRequest;
import cn.edu.hebeu.smbp.service.impl.m5.PharmacyServiceImpl;

import cn.edu.hebeu.smbp.vo.m4.PaidPrescriptionVO;
import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pharmacy")
@PreAuthorize("hasRole('PHARMACIST')")
@RequiredArgsConstructor
public class PharmacyController {
    private final PharmacyServiceImpl pharmacy;


    /**
     * 方法描述: 分页查询已缴费待发药处方
     * @param query 分页参数
     * @param keyword 可选检索关键词
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 已脱敏的待发药处方分页结果
     **/
    @GetMapping("/pending")
    public Result<PageResult<PaidPrescriptionVO>> pending(@Valid @ModelAttribute PageQuery query,
                                                         @RequestParam(required = false) String keyword) {
        return Result.ok(pharmacy.pending(query, keyword));
    }

    /**
     * 方法描述: 提交处方发药确认
     * @param rxId 处方 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作成功响应
     **/
    @PostMapping("/{rxId}/dispense")
    @AntiRepeat(biz = "pharmacy_dispense", key = "#rxId")
    public Result<Void> dispense(@PathVariable Long rxId) {
        pharmacy.dispense(rxId, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    /**
     * 方法描述: 提交审方驳回原因
     * @param rxId 处方 ID
     * @param request 审方驳回请求
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作成功响应
     **/
    @PostMapping("/{rxId}/reject")
    @AntiRepeat(biz = "pharmacy_reject", key = "#rxId")
    public Result<Void> reject(@PathVariable Long rxId, @Valid @RequestBody RejectRequest request) {
        pharmacy.reject(rxId, SecurityContextUtil.getCurrentEmpId(), request.reason());
        return Result.ok();
    }
}
