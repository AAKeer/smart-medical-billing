package cn.edu.hebeu.smbp.controller.m6;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.*;
import cn.edu.hebeu.smbp.dto.m6.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.service.impl.m6.*;
import cn.edu.hebeu.smbp.vo.m6.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/billing")
public class BillingController {
    private final PaymentService payments;
    private final RefundService refunds;

    /**
     * 方法描述: 试算挂号、处方或检查费用
     * @param form 业务信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 三段分账
     **/
    @PostMapping("/preview")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER')")
    public Result<PaymentPreviewVO> preview(@Valid @RequestBody BillingForm.Preview form) {
        return Result.ok(payments.preview(form));
    }

    /**
     * 方法描述: 提交单据结算
     * @param form 结算参数
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 缴费单
     **/
    @PostMapping("/settle")
    @PreAuthorize("hasAnyRole('PATIENT','CASHIER')")
    @AntiRepeat(biz = "settle", key = "#form.bizType + ':' + #form.bizId")
    public Result<PaymentOrder> settle(@Valid @RequestBody BillingForm.Settle form) {
        return Result.ok(payments.settle(form));
    }

    /**
     * 方法描述: 窗口整单退费
     * @param form 退费参数
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 退费记录
     **/
    @PostMapping("/refund")
    @PreAuthorize("hasRole('CASHIER')")
    @AntiRepeat(biz = "refund", key = "#form.payId")
    public Result<RefundRecord> refund(@Valid @RequestBody BillingForm.Refund form) {
        return Result.ok(refunds.refund(form));
    }
}
