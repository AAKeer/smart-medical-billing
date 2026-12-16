package cn.edu.hebeu.smbp.controller.m6;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.dto.m6.*;
import cn.edu.hebeu.smbp.service.impl.m6.*;
import cn.edu.hebeu.smbp.vo.m6.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/billing")
public class BillingQueryController {
    private final BillingQueryService queries;

    /**
     * 方法描述: 查询患者或窗口待缴单
     * @param query 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 分页结果
     **/
    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER')")
    public Result<PageResult<PendingBillVO>> pending(@Valid BillingQuery query) {
        return Result.ok(queries.pending(query));
    }

    /**
     * 方法描述: 查询窗口收退费流水
     * @param query 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 分页结果
     **/
    @GetMapping("/orders")
    @PreAuthorize("hasRole('CASHIER')")
    public Result<PageResult<BillingOrderVO>> orders(@Valid BillingQuery query) {
        return Result.ok(queries.orders(query));
    }

    /**
     * 方法描述: 查询本人收退费记录
     * @param query 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 分页结果
     **/
    @GetMapping("/my")
    @PreAuthorize("hasRole('PATIENT')")
    public Result<PageResult<MyPaymentVO>> my(@Valid BillingQuery query) {
        return Result.ok(queries.mine(query));
    }
}
