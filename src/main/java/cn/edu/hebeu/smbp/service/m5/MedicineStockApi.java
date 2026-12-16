package cn.edu.hebeu.smbp.service.m5;
import cn.edu.hebeu.smbp.dto.m5.StockChangeItemDTO;

import java.util.List;

/**
 * INT-M5-01 & INT-M5-02：M5 药品实时库存扣减与回补契约（M5 -> M4 / M6）。
 * 实现约束：M5 实现该接口与 MedicineQueryApi 的 Bean 仅可依赖 M5 自身 Mapper，严禁反向注入 M4 接口，避免 Spring 循环依赖。
 */
public interface MedicineStockApi {

    /**
     * INT-M5-01：开方先写 prescription 与 prescription_item 取得 rxId 后调用。
     * 校验药品在售(status=1)、未过期(expiry_date >= CURDATE())且库存充足后条件扣库，写入 change_type=2 流水。
     */
    void deductStockForRx(Long rxId, List<StockChangeItemDTO> items, Long doctorEmpId);

    /**
     * INT-M5-02：处方作废、过期回收或整单退费时回补库存，写入 change_type=3（rx_id 非空，系统自动传 operatorId=null）。
     */
    void restoreStockForRx(Long rxId, List<StockChangeItemDTO> items, Long operatorId, String remark);
}
