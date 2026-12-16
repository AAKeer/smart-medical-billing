package cn.edu.hebeu.smbp.service.impl.m4;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import cn.edu.hebeu.smbp.dto.m5.StockChangeItemDTO;
import cn.edu.hebeu.smbp.service.m5.MedicineQueryApi;
import cn.edu.hebeu.smbp.service.m5.MedicineStockApi;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import cn.edu.hebeu.smbp.dto.m4.ConsultForm.*;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.List;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.constant.BizStatus.*;
import cn.edu.hebeu.smbp.entity.*;
import cn.edu.hebeu.smbp.mapper.*;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m4.ConsultRules.*;

@Service
@RequiredArgsConstructor
public class PrescriptionService {
    private final MedicalRecordService records;
    private final PrescriptionMapper prescriptions;
    private final PrescriptionItemMapper items;
    private final MedicineQueryApi medicines;
    private final MedicineStockApi stock;

    /**
     * 方法描述: 为未锁定病历开具处方并扣减库存
     * @param form 处方内容
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新处方
     **/
    @Transactional(rollbackFor = Exception.class)
    public Prescription createPrescription(Rx form, Long doctorId) {
        MedicalRecordService.editable(records.lockOwned(form.recordId(), doctorId));
        return issue(form.recordId(), form.items(), doctorId);
    }

    /**
     * 方法描述: 原接诊医生为已退费或作废的处方重新开方
     * @param oldRxId 原处方主键
     * @param form 新药品明细
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 替代处方
     **/
    @Transactional(rollbackFor = Exception.class)
    public Prescription reissuePrescription(Long oldRxId, Reissue form, Long doctorId) {
        var old = lockRx(prescriptions, oldRxId);
        records.lockOwned(old.getRecordId(), doctorId);
        if (old.getStatus() != RxStatus.REFUNDED_OR_VOID) throw new BizException(BIZ_STATUS_INVALID);
        return issue(old.getRecordId(), form.items(), doctorId);
    }

    private Prescription issue(Long recordId, List<Drug> drugs, Long doctorId) {
        var lines = drugs.stream().sorted(Comparator.comparing(Drug::drugId)).map(this::quote).toList();
        var total = lines.stream().map(i -> i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.precision() > 10) throw new BizException(PARAM_INVALID, "处方金额超限");
        var rx = new Prescription();
        rx.setRxNo(BizNoGenerator.nextNo(BizNoGenerator.RX));
        rx.setRecordId(recordId);
        rx.setExpireAt(LocalDateTime.now().plusHours(24).withNano(0));
        rx.setStatus(RxStatus.UNPAID);
        rx.setTotalAmount(total);
        // 新行由 INSERT 持有排他锁，明细和库存流水均依赖该处方主键。
        changed(prescriptions.insert(rx));
        for (var line : lines) {
            line.setRxId(rx.getRxId());
            changed(items.insert(line));
        }
        stock.deductStockForRx(rx.getRxId(), quantities(lines), doctorId);
        return rx;
    }

    private PrescriptionItem quote(Drug drug) {
        var snapshot = require(medicines.getMedicineSnapshot(drug.drugId()));
        if (snapshot.getStatus() != BizStatus.ENABLE || snapshot.getExpiryDate().isBefore(LocalDate.now())) {
            throw new BizException(BIZ_STATUS_INVALID, "药品已停用或过期");
        }
        if (snapshot.getStockQty() < drug.quantity()) throw new BizException(RESOURCE_INSUFFICIENT);
        var item = new PrescriptionItem();
        item.setDrugId(drug.drugId());
        item.setQuantity(drug.quantity());
        item.setDosageUsage(drug.dosageUsage());
        item.setUnitPrice(snapshot.getRetailPrice().setScale(2, RoundingMode.HALF_UP));
        return item;
    }

    /**
     * 方法描述: 原接诊医生作废未缴费处方并回补库存
     * @param rxId 处方主键
     * @param doctorId 医生员工编号
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void voidUnpaidRx(Long rxId, Long doctorId) {
        var rx = lockRx(prescriptions, rxId);
        records.lockOwned(rx.getRecordId(), doctorId);
        if (rx.getStatus() != RxStatus.UNPAID) throw new BizException(BIZ_STATUS_INVALID);
        changed(prescriptions.update(null, unpaid(rxId)));
        restore(rxId, doctorId, "医生作废未缴费处方");
    }

    /**
     * 方法描述: 查询到期未支付处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 待回收主键列表
     **/
    public List<Long> expiredIds() {
        return prescriptions.selectList(new QueryWrapper<Prescription>().select("rx_id")
                .eq("status", RxStatus.UNPAID).apply("expire_at < NOW()")).stream().map(Prescription::getRxId).toList();
    }

    /**
     * 方法描述: 逐条锁定过期处方并在条件更新成功后回补
     * @param rxId 处方主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void expire(Long rxId) {
        // 条件 UPDATE 获取处方行锁，其他实例已回收或已支付时直接跳过。
        if (prescriptions.update(null, unpaid(rxId).apply("expire_at < NOW()")) == 1) {
            restore(rxId, null, "未缴费处方过期自动作废");
        }
    }

    private UpdateWrapper<Prescription> unpaid(Long id) {
        return new UpdateWrapper<Prescription>().eq("rx_id", id).eq("status", RxStatus.UNPAID)
                .set("status", RxStatus.REFUNDED_OR_VOID);
    }

    private void restore(Long rxId, Long operator, String remark) {
        var lines = items.selectList(new QueryWrapper<PrescriptionItem>().eq("rx_id", rxId).orderByAsc("drug_id"));
        stock.restoreStockForRx(rxId, quantities(lines), operator, remark);
    }

    private List<StockChangeItemDTO> quantities(List<PrescriptionItem> lines) {
        return lines.stream().map(i -> new StockChangeItemDTO(i.getDrugId(), i.getQuantity())).toList();
    }
}
