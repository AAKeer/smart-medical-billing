package cn.edu.hebeu.smbp.controller.m5;

import cn.edu.hebeu.smbp.dto.m5.MedicineForm;
import cn.edu.hebeu.smbp.dto.m5.MedicineSearchQuery;
import cn.edu.hebeu.smbp.service.impl.m5.MedicineManageServiceImpl;
import cn.edu.hebeu.smbp.service.impl.m5.MedicineReadService;
import cn.edu.hebeu.smbp.vo.m5.MedicineWarningsVO;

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

    /**
     * 方法描述: 按当前角色分页检索药品
     * @param query 药品筛选条件与分页参数
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 药品分页结果
     **/
    @GetMapping
    @PreAuthorize("hasAnyRole('PHARMACIST','DOCTOR')")
    public Result<PageResult<Medicine>> search(@Valid @ModelAttribute MedicineSearchQuery query) {
        return Result.ok(read.search(query, SecurityContextUtil.hasRole(RoleCode.DOCTOR)));
    }

    /**
     * 方法描述: 新增药品档案
     * @param form 药品档案与初始库存
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新药品 ID
     **/
    @PostMapping
    @AntiRepeat(biz = "medicine_create", key = "#form.drugCode")
    public Result<Long> create(@Valid @RequestBody MedicineForm.Create form) {
        return Result.ok(manage.create(form, SecurityContextUtil.getCurrentEmpId()));
    }

    /**
     * 方法描述: 维护药品档案及效期
     * @param drugId 药品 ID
     * @param form 药品档案
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作成功响应
     **/
    @PutMapping("/{drugId}")
    @AntiRepeat(biz = "medicine_update", key = "#drugId")
    public Result<Void> update(@PathVariable Long drugId, @Valid @RequestBody MedicineForm form) {
        manage.update(drugId, form);
        return Result.ok();
    }

    /**
     * 方法描述: 登记药品入库
     * @param drugId 药品 ID
     * @param form 入库数量及可选采购信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作成功响应
     **/
    @PostMapping("/{drugId}/inbound")
    @AntiRepeat(biz = "medicine_inbound", key = "#drugId")
    public Result<Void> inbound(@PathVariable Long drugId, @Valid @RequestBody MedicineForm.Inbound form) {
        manage.inbound(drugId, form, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    /**
     * 方法描述: 提交实盘库存
     * @param drugId 药品 ID
     * @param form 实盘目标库存及备注
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 操作成功响应
     **/
    @PostMapping("/{drugId}/adjust")
    @AntiRepeat(biz = "medicine_adjust", key = "#drugId")
    public Result<Void> adjust(@PathVariable Long drugId, @Valid @RequestBody MedicineForm.Adjust form) {
        manage.adjust(drugId, form, SecurityContextUtil.getCurrentEmpId());
        return Result.ok();
    }

    /**
     * 方法描述: 查询库存与效期预警
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 低库存、超上限及近效期或过期药品列表
     **/
    @GetMapping("/warnings")
    public Result<MedicineWarningsVO> warnings() {
        return Result.ok(read.warnings());
    }

    /**
     * 方法描述: 分页查询指定药品的库存流水
     * @param drugId 药品 ID
     * @param query 分页参数
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 库存流水分页结果
     **/
    @GetMapping("/{drugId}/stock-logs")
    public Result<PageResult<MedicineStockLog>> stockLogs(@PathVariable Long drugId, @Valid @ModelAttribute PageQuery query) {
        return Result.ok(read.stockLogs(drugId, query));
    }
}
