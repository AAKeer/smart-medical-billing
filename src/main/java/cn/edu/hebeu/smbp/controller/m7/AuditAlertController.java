package cn.edu.hebeu.smbp.controller.m7;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.dto.m7.AlertQuery;
import cn.edu.hebeu.smbp.dto.m7.ReviewRequest;
import cn.edu.hebeu.smbp.entity.InsuranceAuditAlert;
import cn.edu.hebeu.smbp.service.impl.m7.AuditAlertService;
import cn.edu.hebeu.smbp.vo.m7.AlertDetailVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit/alerts")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AuditAlertController {
    private final AuditAlertService service;

    /**
     * 方法描述: 分页筛选医保预警
     * @param query 查询条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 预警分页
     **/
    @GetMapping
    public Result<PageResult<InsuranceAuditAlert>> page(@Valid AlertQuery query) {
        return Result.ok(service.page(query));
    }

    /**
     * 方法描述: 调阅医保预警关联明细
     * @param alertId 预警主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 预警详情
     **/
    @GetMapping("/{alertId}")
    public Result<AlertDetailVO> detail(@PathVariable @Positive Long alertId) {
        return Result.ok(service.detail(alertId));
    }

    /**
     * 方法描述: 提交管理员复核结论
     * @param alertId 预警主键
     * @param request 复核状态及备注
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 复核结果
     **/
    @PostMapping("/{alertId}/review")
    @AntiRepeat(biz = "audit_review", key = "#alertId")
    public Result<Void> review(@PathVariable @Positive Long alertId, @Valid @RequestBody ReviewRequest request) {
        service.review(alertId, request, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }
}
