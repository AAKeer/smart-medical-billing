package cn.edu.hebeu.smbp.module.m5;

import cn.edu.hebeu.smbp.common.constant.BizStatus;
import cn.edu.hebeu.smbp.common.result.PageQuery;
import cn.edu.hebeu.smbp.common.result.PageResult;
import cn.edu.hebeu.smbp.entity.Medicine;
import cn.edu.hebeu.smbp.entity.MedicineStockLog;
import cn.edu.hebeu.smbp.mapper.MedicineMapper;
import cn.edu.hebeu.smbp.mapper.MedicineStockLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MedicineReadService {
    private final MedicineMapper medicines;
    private final MedicineStockLogMapper logs;

    @Getter
    @Setter
    public static class Search extends PageQuery {
        private String drugCode;
        private String drugName;
        private String category;
        @Min(0) @Max(1)
        private Integer status;
    }

    public record Warnings(List<Medicine> lowStock, List<Medicine> highStock, List<Medicine> expiring) {}

    /**
     * 方法描述: 分页查询药品，医生仅可查看有库存且在售有效的药品
     * @param query 药品筛选条件与分页参数
     * @param doctor 是否按医生权限查询
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 药品分页结果
     **/
    public PageResult<Medicine> search(Search query, boolean doctor) {
        QueryWrapper<Medicine> filter = new QueryWrapper<Medicine>()
                .like(StringUtils.hasText(query.drugCode), "drug_code", query.drugCode)
                .like(StringUtils.hasText(query.drugName), "drug_name", query.drugName)
                .eq(StringUtils.hasText(query.category), "category", query.category)
                .eq(query.status != null, "status", query.status)
                .orderByAsc("drug_id");
        if (doctor) {
            filter.eq("status", BizStatus.ENABLE).apply("expiry_date >= CURDATE()").gt("stock_qty", 0)
                    .select("drug_id", "drug_code", "drug_name", "category", "spec", "unit", "retail_price",
                            "stock_qty", "expiry_date", "is_reimbursable", "reimburse_ratio", "status");
        }
        return PageResult.from(medicines.selectPage(query.toPage(), filter));
    }

    /**
     * 方法描述: 按操作时间和流水 ID 倒序分页查询库存流水
     * @param drugId 药品 ID
     * @param query 分页参数
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 库存流水分页结果
     **/
    public PageResult<MedicineStockLog> stockLogs(Long drugId, PageQuery query) {
        return PageResult.from(logs.selectPage(query.toPage(), new QueryWrapper<MedicineStockLog>()
                .eq("drug_id", drugId).orderByDesc("created_at", "log_id")));
    }

    /**
     * 方法描述: 按库存上下限和未来 30 天的效期阈值筛选药品
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 低库存、超上限及近效期或过期药品列表
     **/
    @Transactional(readOnly = true)
    public Warnings warnings() {
        return new Warnings(
                medicines.selectList(new QueryWrapper<Medicine>().apply("stock_qty < min_stock").orderByAsc("drug_id")),
                medicines.selectList(new QueryWrapper<Medicine>().apply("stock_qty > max_stock").orderByAsc("drug_id")),
                medicines.selectList(new QueryWrapper<Medicine>()
                        .apply("expiry_date <= DATE_ADD(CURDATE(), INTERVAL 30 DAY)")
                        .orderByAsc("expiry_date", "drug_id")));
    }
}
