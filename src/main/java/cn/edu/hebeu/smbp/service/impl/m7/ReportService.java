package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.dto.m7.ReportRange;
import cn.edu.hebeu.smbp.dto.m7.RevenueGroup;
import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.mapper.m7.ReportMapper;
import cn.edu.hebeu.smbp.service.m2.BaseDataQueryApi;
import cn.edu.hebeu.smbp.vo.m7.ExportRow;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class ReportService {
    private final ReportMapper reports;
    private final BaseDataQueryApi baseData;

    /**
     * 方法描述: 按当前收费员的实际收退费流水日结
     * @param date 日结日期
     * @param cashierId 当前员工主键
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 个人日结
     **/
    public Daily daily(LocalDate date, Long cashierId) {
        var window = new ReportRange(date, date).window(cashierId, false);
        return new Daily(date, cashierId, summarize(reports.revenue(window)));
    }

    /**
     * 方法描述: 汇总全院、经办人、科室接诊及支付与业务构成
     * @param range 统计日期范围
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 运营看板
     **/
    @Transactional(readOnly = true)
    public Dashboard dashboard(ReportRange range) {
        var window = range.window(null, false);
        var rows = reports.revenue(window);
        var total = summarize(rows);
        var departments = group(rows, RevenueGroup::deptId);
        Map<Long, Long> visits = new HashMap<>();
        reports.visits(window).forEach(v -> visits.put(v.deptId(), v.visits()));
        var distribution = baseData.getDeptStatsSummary().stream().map(d ->
                new Department(d.getDeptId(), d.getDeptName(), visits.getOrDefault(d.getDeptId(), 0L),
                        summarize(departments.getOrDefault(d.getDeptId(), List.of())))).toList();
        var cashiers = group(rows, RevenueGroup::cashierId).entrySet().stream()
                .map(e -> new Cashier(e.getKey(), summarize(e.getValue()))).toList();
        return new Dashboard(total, distribution, cashiers,
                shares(rows, RevenueGroup::payMethod, total.paidAmount()),
                shares(rows, RevenueGroup::bizType, total.paidAmount()));
    }

    private static Summary summarize(List<RevenueGroup> rows) {
        long count = 0;
        long refunds = 0;
        BigDecimal paid = BigDecimal.ZERO.setScale(2);
        BigDecimal refunded = BigDecimal.ZERO.setScale(2);
        for (var row : rows) {
            count += row.payCount();
            refunds += row.refundCount();
            paid = paid.add(row.paidAmount());
            refunded = refunded.add(row.refundAmount());
        }
        return new Summary(count, paid, refunds, refunded, paid.subtract(refunded));
    }

    private static <K> Map<K, List<RevenueGroup>> group(List<RevenueGroup> rows, Function<RevenueGroup, K> key) {
        // 线上自助缴费没有经办员工，保留 null 分组以便全院对账。
        Map<K, List<RevenueGroup>> groups = new LinkedHashMap<>();
        for (var row : rows) {
            groups.computeIfAbsent(key.apply(row), ignored -> new ArrayList<>()).add(row);
        }
        return groups;
    }

    private static List<Share> shares(List<RevenueGroup> rows, Function<RevenueGroup, Integer> key, BigDecimal total) {
        return group(rows, key).entrySet().stream().map(entry -> {
            var summary = summarize(entry.getValue());
            var percentage = total.signum() == 0 ? BigDecimal.ZERO.setScale(2)
                    : summary.paidAmount().movePointRight(2).divide(total, 2, RoundingMode.HALF_UP);
            return new Share(entry.getKey(), percentage, summary);
        }).toList();
    }

    /**
     * 方法描述: 在输出前校验导出日期与实际行数并脱敏
     * @param range 导出日期范围
     * @param cashierId 收费员本人主键，管理员全院导出时为空
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 脱敏流水
     **/
    public List<ExportRow> export(ReportRange range, Long cashierId) {
        var rows = reports.exportRows(range.window(cashierId, true));
        if (rows.size() > 10_000) {
            throw new BizException(ErrorCode.QUERY_OR_EXPORT_EXCEEDED);
        }
        rows.forEach(ExportRow::mask);
        return rows;
    }
}
