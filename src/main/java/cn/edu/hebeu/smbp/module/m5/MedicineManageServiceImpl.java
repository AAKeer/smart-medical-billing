package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.api.m4.PrescriptionPharmacyApi;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.StockChangeType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.module.m5.MedicineRules.*;

@Service
@RequiredArgsConstructor
public class MedicineManageServiceImpl {
    private final MedicineMapper medicines;
    private final MedicineStockLogMapper logs;
    private final PrescriptionPharmacyApi prescriptions;

    @Transactional(rollbackFor = Exception.class)
    public Long create(MedicineForm.Create form, Long empId) {
        Medicine drug = prepare(form, null);
        drug.setStockQty(form.getStockQty());
        try {
            checkWrite(medicines.insert(drug));
        } catch (DuplicateKeyException ex) {
            throw new BizException(BIZ_ALREADY_EXISTS, "药品编码已存在");
        }
        if (drug.getStockQty() > 0) {
            logChange(logs, drug, INBOUND, drug.getStockQty(), null, empId, "初始入库");
        }
        return drug.getDrugId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long drugId, MedicineForm form) {
        Medicine current = lock(medicines, drugId);
        checkExpiry(current, form.getExpiryDate());
        Medicine drug = prepare(form, drugId);
        try {
            checkWrite(medicines.updateById(drug));
        } catch (DuplicateKeyException ex) {
            throw new BizException(BIZ_ALREADY_EXISTS, "药品编码已存在");
        }
    }

    private Medicine prepare(MedicineForm form, Long id) {
        if (form.getMaxStock() < form.getMinStock()) {
            throw new BizException(BIZ_RULE_INVALID, "库存上限不能低于下限");
        }
        Medicine drug = form.toMedicine();
        drug.setDrugId(id);
        if (medicines.selectCount(new QueryWrapper<Medicine>().eq("drug_code", drug.getDrugCode())
                .ne(id != null, "drug_id", id)) > 0) {
            throw new BizException(BIZ_ALREADY_EXISTS, "药品编码已存在");
        }
        return drug;
    }

    private void checkExpiry(Medicine current, LocalDate expiry) {
        if (expiry != null && !expiry.equals(current.getExpiryDate())
                && (current.getStockQty() > 0 || prescriptions.hasUnfinishedRxForDrug(current.getDrugId()))) {
            throw new BizException(BIZ_RULE_INVALID, "有库存或未完结处方，禁止变更效期");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void inbound(Long drugId, MedicineForm.Inbound form, Long empId) {
        if (form.quantity() == null || form.quantity() <= 0) {
            throw new BizException(PARAM_INVALID, "入库数量必须为正数");
        }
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

    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long drugId, MedicineForm.Adjust form, Long empId) {
        if ((form.targetStockQty() == null) == (form.deltaQty() == null)) {
            throw new BizException(PARAM_INVALID, "目标库存和调整量须且仅须填写一项");
        }
        Medicine current = lock(medicines, drugId);
        long delta = form.deltaQty() != null ? form.deltaQty() : (long) form.targetStockQty() - current.getStockQty();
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
