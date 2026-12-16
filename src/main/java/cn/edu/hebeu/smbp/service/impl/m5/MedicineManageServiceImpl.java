package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.dto.m5.MedicineForm;
import cn.edu.hebeu.smbp.service.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.StockChangeType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m5.MedicineRules.*;

@Service
@RequiredArgsConstructor
public class MedicineManageServiceImpl {
    private final MedicineMapper medicines;
    private final MedicineStockLogMapper logs;
    private final PrescriptionPharmacyApi prescriptions;

    /**
     * 方法描述: 创建药品档案并为正数初始库存登记入库流水
     * @param form 药品档案与初始库存
     * @param empId 操作药师员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 新药品 ID
     **/
    @Transactional(rollbackFor = Exception.class)
    public Long create(MedicineForm.Create form, Long empId) {
        Medicine drug = prepare(form, null);
        drug.setStockQty(form.getStockQty());
        checkWrite(medicines.insert(drug));
        if (drug.getStockQty() > 0) {
            logChange(logs, drug, INBOUND, drug.getStockQty(), null, empId, "初始入库");
        }
        return drug.getDrugId();
    }

    /**
     * 方法描述: 校验单批次效期与库存上下限后更新药品档案
     * @param drugId 药品 ID
     * @param form 药品档案
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void update(Long drugId, MedicineForm form) {
        Medicine current = lock(medicines, drugId);
        checkExpiry(current, form.getExpiryDate());
        Medicine drug = prepare(form, drugId);
        checkWrite(medicines.updateById(drug));
    }

    private Medicine prepare(MedicineForm form, Long id) {
        if (form.getMaxStock() < form.getMinStock()) {
            throw new BizException(BIZ_RULE_INVALID, "库存上限不能低于下限");
        }
        Medicine drug = form.toMedicine();
        drug.setDrugId(id);
        return drug;
    }

    private void checkExpiry(Medicine current, LocalDate expiry) {
        if (expiry != null && !expiry.equals(current.getExpiryDate())
                && (current.getStockQty() > 0 || prescriptions.hasUnfinishedRxForDrug(current.getDrugId()))) {
            throw new BizException(BIZ_RULE_INVALID, "有库存或未完结处方，禁止变更效期");
        }
    }

    /**
     * 方法描述: 校验单批次效期后增加库存并记录流水
     * @param drugId 药品 ID
     * @param form 入库数量及可选采购信息
     * @param empId 操作药师员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void inbound(Long drugId, MedicineForm.Inbound form, Long empId) {
        Medicine current = lock(medicines, drugId);
        checkExpiry(current, form.expiryDate());
        UpdateWrapper<Medicine> update = new UpdateWrapper<>();
        if (form.expiryDate() != null) {
            update.set("expiry_date", form.expiryDate());
        }
        if (form.purchasePrice() != null) {
            update.set("purchase_price", form.purchasePrice().setScale(2, RoundingMode.HALF_UP));
        }
        if (form.supplierName() != null) {
            update.set("supplier_name", form.supplierName());
        }
        change(current, update, form.quantity(), INBOUND, empId, form.remark());
    }

    /**
     * 方法描述: 比较实盘数量与锁定库存，按差额校准库存并记录流水
     * @param drugId 药品 ID
     * @param form 实盘目标库存及备注
     * @param empId 操作药师员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long drugId, MedicineForm.Adjust form, Long empId) {
        Medicine current = lock(medicines, drugId);
        long delta = (long) form.targetStockQty() - current.getStockQty();
        change(current, new UpdateWrapper<>(), delta, STOCKTAKE, empId, form.remark());
    }

    private void change(Medicine current, UpdateWrapper<Medicine> update, long delta,
                        int type, Long empId, String remark) {
        long after = current.getStockQty() + delta;
        if (delta == 0 || after < 0 || after > Integer.MAX_VALUE) {
            throw new BizException(BIZ_RULE_INVALID, "库存未变化或超出允许范围");
        }
        update.eq("drug_id", current.getDrugId()).eq("stock_qty", current.getStockQty())
                .set("stock_qty", (int) after);
        checkWrite(medicines.update(null, update));
        current.setStockQty((int) after);
        logChange(logs, current, type, (int) delta, null, empId, remark);
    }
}
