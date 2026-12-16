package cn.edu.hebeu.smbp.service.impl.m6;

import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import cn.edu.hebeu.smbp.dto.m6.BillingQuery;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.PatientBillingDetailViewMapper;
import cn.edu.hebeu.smbp.mapper.RefundRecordMapper;
import cn.edu.hebeu.smbp.mapper.m6.BillingReadMapper;
import cn.edu.hebeu.smbp.vo.m6.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.PayStatus.REFUNDED;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BillingQueryService {
    private final PatientBillingDetailViewMapper details;
    private final RefundRecordMapper refunds;
    private final BillingReadMapper reads;

    /**
     * 方法描述: 按患者权限查询有效待缴单
     * @param q 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏待缴分页
     **/
    public PageResult<PendingBillVO> pending(BillingQuery q) {
        var page = reads.pending(q.toPage(), BillingScope.check(q.getPatientId()), q.getBizType());
        for (var row : page.getRecords()) {
            row.setFullName(DesensitizeUtil.maskName(row.getFullName()));
            row.setDoctorName(DesensitizeUtil.maskName(row.getDoctorName()));
        }
        return PageResult.from(page);
    }

    /**
     * 方法描述: 查询窗口收退费及原单状态
     * @param q 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏收退费分页
     **/
    public PageResult<BillingOrderVO> orders(BillingQuery q) {
        var page = reads.orders(q.toPage(), q);
        page.getRecords().forEach(row -> row.setPatientName(DesensitizeUtil.maskName(row.getPatientName())));
        return PageResult.from(page);
    }

    /**
     * 方法描述: 读取本人缴费视图并批量补全退费摘要
     * @param q 分页与筛选条件
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 本人收退费分页
     **/
    public PageResult<MyPaymentVO> mine(BillingQuery q) {
        var page = details.selectPage(q.toPage(), new QueryWrapper<PatientBillingDetailView>()
                .eq("patient_id", BillingScope.check(q.getPatientId()))
                .eq(q.getBizType() != null, "biz_type", q.getBizType())
                .eq(q.getStatus() != null, "status", q.getStatus())
                .eq(q.getPayNo() != null, "pay_no", q.getPayNo()).orderByDesc("paid_at", "pay_id"));
        var ids = page.getRecords().stream().filter(row -> row.getStatus() == REFUNDED)
                .map(PatientBillingDetailView::getPayId).toList();
        Map<Long, RefundRecord> byId = ids.isEmpty() ? Map.of() : refunds.selectList(
                new QueryWrapper<RefundRecord>().in("pay_id", ids)).stream()
                .collect(Collectors.toMap(RefundRecord::getPayId, Function.identity()));
        var rows = page.getRecords().stream().map(row -> {
            row.setPatientName(DesensitizeUtil.maskName(row.getPatientName()));
            var refund = byId.get(row.getPayId());
            return refund == null ? new MyPaymentVO(row, null, null, null)
                    : new MyPaymentVO(row, refund.getRefundNo(), refund.getRefundAmount(), refund.getRefundedAt());
        }).toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }
}
