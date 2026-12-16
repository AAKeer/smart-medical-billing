package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.common.constant.BizStatus.CardStatus;
import cn.edu.hebeu.smbp.common.constant.BizStatus.PayStatus;
import cn.edu.hebeu.smbp.dto.m7.ReportRange;
import cn.edu.hebeu.smbp.mapper.m7.ReportMapper;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Forecast;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Trend;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ForecastService {
    private final ReportMapper reports;

    /**
     * 方法描述: 补齐近七日净营收和接诊人次并预测未来七日，汇总支付建议
     * @param today 统计基准日
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 历史与预测序列及建议人数
     **/
    public Forecast forecast(LocalDate today) {
        var window = new ReportRange(today.minusDays(6), today).window(null, false);
        Map<LocalDate, Trend> actual = new HashMap<>();
        reports.history(window).forEach(row -> actual.put(row.date(), row));
        List<Trend> history = new ArrayList<>();
        List<Trend> future = new ArrayList<>();
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal weightedIncome = BigDecimal.ZERO;
        long visits = 0;
        long weightedVisits = 0;
        for (int i = -3; i <= 3; i++) {
            LocalDate date = today.plusDays(i - 3);
            Trend row = actual.getOrDefault(date, new Trend(date, BigDecimal.ZERO.setScale(2), 0));
            history.add(row);
            income = income.add(row.netIncome());
            weightedIncome = weightedIncome.add(row.netIncome().multiply(BigDecimal.valueOf(i)));
            visits += row.visits();
            weightedVisits += row.visits() * i;
        }
        for (int d = 1; d <= 7; d++) {
            future.add(new Trend(today.plusDays(d), predict(income, weightedIncome, d, 2),
                    predict(BigDecimal.valueOf(visits), BigDecimal.valueOf(weightedVisits), d, 0).longValueExact()));
        }
        var advice = reports.advice(today.minusDays(29).atStartOfDay(), window.end(),
                PayStatus.PAID, CardStatus.NORMAL);
        return new Forecast(history, future, advice);
    }

    private static BigDecimal predict(BigDecimal sum, BigDecimal weighted, int day, int scale) {
        // 中心化日期 -3..3 的平方和为 28。均值与斜率通分后只在最终结果舍入。
        return sum.multiply(BigDecimal.valueOf(4)).add(weighted.multiply(BigDecimal.valueOf(3 + day)))
                .max(BigDecimal.ZERO).divide(BigDecimal.valueOf(28), scale, RoundingMode.HALF_UP);
    }
}
