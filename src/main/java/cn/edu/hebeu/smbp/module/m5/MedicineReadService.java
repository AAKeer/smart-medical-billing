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

    public PageResult<MedicineStockLog> stockLogs(Long drugId, PageQuery query) {
        return PageResult.from(logs.selectPage(query.toPage(), new QueryWrapper<MedicineStockLog>()
                .eq("drug_id", drugId).orderByDesc("created_at", "log_id")));
    }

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
