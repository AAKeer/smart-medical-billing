package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.entity.MedicineStockLog;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;

final class MedicineRules {
    private MedicineRules() {}

    static Medicine require(Medicine drug) {
        if (drug == null) {
            throw new BizException(NOT_FOUND, "药品不存在");
        }
        return drug;
    }

    static Medicine lock(MedicineMapper mapper, Long id) {
        return require(mapper.selectOne(new QueryWrapper<Medicine>().eq("drug_id", id).last("FOR UPDATE")));
    }

    static void checkSale(Medicine drug) {
        if (!Integer.valueOf(BizStatus.ENABLE).equals(drug.getStatus())
                || drug.getExpiryDate() == null || drug.getExpiryDate().isBefore(LocalDate.now())) {
            throw new BizException(BIZ_STATUS_INVALID, "药品已停用或过期");
        }
    }

    static void checkWrite(int rows) {
        if (rows != 1) {
            throw new BizException(CONCURRENT_CONFLICT);
        }
    }

    static void logChange(MedicineStockLogMapper logs, Medicine drug, int type, int delta,
                          Long rxId, Long operatorId, String remark) {
        MedicineStockLog log = new MedicineStockLog();
        log.setDrugId(drug.getDrugId());
        log.setChangeType(type);
        log.setChangeQty(delta);
        log.setStockAfter(drug.getStockQty());
        log.setRxId(rxId);
        log.setOperatorId(operatorId);
        log.setRemark(remark);
        checkWrite(logs.insert(log));
    }
}
