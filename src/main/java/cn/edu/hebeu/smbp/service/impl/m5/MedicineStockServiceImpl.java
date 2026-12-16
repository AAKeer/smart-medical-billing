package cn.edu.hebeu.smbp.service.impl.m5;

import cn.edu.hebeu.smbp.service.m5.MedicineQueryApi;
import cn.edu.hebeu.smbp.dto.m5.MedicineSnapshot;
import cn.edu.hebeu.smbp.service.m5.MedicineStockApi;
import cn.edu.hebeu.smbp.dto.m5.StockChangeItemDTO;
import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static cn.edu.hebeu.smbp.common.constant.BizStatus.StockChangeType.*;
import static cn.edu.hebeu.smbp.common.exception.ErrorCode.*;
import static cn.edu.hebeu.smbp.service.impl.m5.MedicineRules.*;

@Service
@RequiredArgsConstructor
public class MedicineStockServiceImpl implements MedicineStockApi, MedicineQueryApi {
    private final MedicineMapper medicines;
    private final MedicineStockLogMapper logs;

    /**
     * 方法描述: 查询药品价格、库存、效期及医保信息
     * @param drugId 药品 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 药品快照
     **/
    @Override
    public MedicineSnapshot getMedicineSnapshot(Long drugId) {
        Medicine drug = require(medicines.selectById(drugId));
        return new MedicineSnapshot(drugId, drug.getDrugCode(), drug.getDrugName(), drug.getSpec(),
                drug.getUnit(), drug.getRetailPrice(), drug.getStockQty(), drug.getExpiryDate(),
                drug.getIsReimbursable(), drug.getReimburseRatio(), drug.getStatus());
    }

    /**
     * 方法描述: 按药品 ID 升序锁定并核验药品，扣减开方库存并记录流水
     * @param rxId 处方 ID
     * @param items 处方药品及扣减数量
     * @param doctorEmpId 开方医生员工 ID
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductStockForRx(Long rxId, List<StockChangeItemDTO> items, Long doctorEmpId) {
        if (doctorEmpId == null) {
            throw new BizException(PARAM_INVALID, "缺少开方医生");
        }
        quantities(rxId, items).forEach((id, qty) -> {
            Medicine locked = lock(medicines, id);
            checkSale(locked);
            int rows = medicines.update(null, new UpdateWrapper<Medicine>()
                    .setSql("stock_qty = stock_qty - {0}", qty)
                    .eq("drug_id", id).eq("status", BizStatus.ENABLE)
                    .apply("expiry_date >= CURDATE()").ge("stock_qty", qty));
            if (rows == 0) {
                throw new BizException(RESOURCE_INSUFFICIENT, "药品库存不足");
            }
            locked.setStockQty(locked.getStockQty() - qty);
            logChange(logs, locked, RX_DEDUCT, -qty, rxId, doctorEmpId, null);
        });
    }

    /**
     * 方法描述: 按药品 ID 升序回补作废或退费处方的库存并记录流水
     * @param rxId 处方 ID
     * @param items 处方药品及回补数量
     * @param operatorId 操作员工 ID，系统自动回补时可为空
     * @param remark 回补备注
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restoreStockForRx(Long rxId, List<StockChangeItemDTO> items, Long operatorId, String remark) {
        if (remark != null && remark.length() > 200) {
            throw new BizException(PARAM_INVALID, "库存备注不能超过200字");
        }
        quantities(rxId, items).forEach((id, qty) -> {
            int rows = medicines.update(null, new UpdateWrapper<Medicine>()
                    .setSql("stock_qty = stock_qty + {0}", qty).eq("drug_id", id));
            if (rows == 0) {
                throw new BizException(NOT_FOUND, "药品不存在");
            }
            logChange(logs, require(medicines.selectById(id)), RX_RESTORE, qty, rxId, operatorId, remark);
        });
    }

    private Map<Long, Integer> quantities(Long rxId, List<StockChangeItemDTO> items) {
        if (rxId == null || items == null || items.isEmpty()) {
            throw new BizException(PARAM_INVALID, "缺少处方或药品明细");
        }
        // 先校验整单并合并重复药品，两个方向按相同顺序取锁。
        Map<Long, Integer> sorted = new TreeMap<>();
        for (StockChangeItemDTO item : items) {
            if (item == null || item.getDrugId() == null || item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new BizException(PARAM_INVALID, "药品及正整数数量必填");
            }
            int previous = sorted.getOrDefault(item.getDrugId(), 0);
            if (item.getQuantity() > Integer.MAX_VALUE - previous) {
                throw new BizException(PARAM_INVALID, "药品数量超出范围");
            }
            sorted.put(item.getDrugId(), previous + item.getQuantity());
        }
        return sorted;
    }
}
