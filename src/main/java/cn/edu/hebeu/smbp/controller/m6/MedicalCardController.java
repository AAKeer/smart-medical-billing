package cn.edu.hebeu.smbp.controller.m6;

import java.math.BigDecimal;
import jakarta.validation.constraints.Positive;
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
@RequestMapping("/api/v1/cards")
@PreAuthorize("hasRole('CASHIER')")
public class MedicalCardController {
    private final MedicalCardService cards;

    /**
     * 方法描述: 分页查询卡台账
     * @param query 分页条件
     * @param patientId 患者编号
     * @param cardNo 卡号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 医疗卡分页
     **/
    @GetMapping
    public Result<PageResult<MedicalCard>> list(@Valid PageQuery query, @RequestParam(required = false) @Positive Long patientId,
                                                @RequestParam(required = false) String cardNo) {
        return Result.ok(cards.list(query, patientId, cardNo));
    }

    /**
     * 方法描述: 查询本人卡及流水
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 当前卡和近九十天流水
     **/
    @GetMapping("/me")
    @PreAuthorize("hasRole('PATIENT')")
    public Result<MyCardVO> mine() {
        return Result.ok(cards.mine());
    }

    /**
     * 方法描述: 为患者办卡
     * @param form 办卡信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新卡
     **/
    @PostMapping
    @AntiRepeat(biz = "cardIssue", key = "#form.patientId")
    public Result<MedicalCard> issue(@Valid @RequestBody CardForm.Issue form) {
        return Result.ok(cards.issue(form.patientId()));
    }

    /**
     * 方法描述: 窗口充值
     * @param cardId 卡编号
     * @param form 充值信息
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 充值后卡信息
     **/
    @PostMapping("/{cardId}/recharge")
    @AntiRepeat(biz = "cardRecharge", key = "#cardId")
    public Result<MedicalCard> recharge(@PathVariable @Positive Long cardId, @Valid @RequestBody CardForm.Recharge form) {
        return Result.ok(cards.recharge(cardId, form.amount()));
    }

    /**
     * 方法描述: 挂失
     * @param cardId 卡编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 卡信息
     **/
    @PostMapping("/{cardId}/loss")
    @AntiRepeat(biz = "cardLoss", key = "#cardId")
    public Result<MedicalCard> loss(@PathVariable @Positive Long cardId) {
        return Result.ok(cards.changeLoss(cardId, true));
    }

    /**
     * 方法描述: 解挂
     * @param cardId 卡编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 卡信息
     **/
    @PostMapping("/{cardId}/unloss")
    @AntiRepeat(biz = "cardUnloss", key = "#cardId")
    public Result<MedicalCard> unloss(@PathVariable @Positive Long cardId) {
        return Result.ok(cards.changeLoss(cardId, false));
    }

    /**
     * 方法描述: 注销退余
     * @param cardId 卡编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 退还金额
     **/
    @PostMapping("/{cardId}/cancel")
    @AntiRepeat(biz = "cardCancel", key = "#cardId")
    public Result<BigDecimal> cancel(@PathVariable @Positive Long cardId) {
        return Result.ok(cards.cancel(cardId));
    }
}
