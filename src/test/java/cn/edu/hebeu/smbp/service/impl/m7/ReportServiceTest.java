package cn.edu.hebeu.smbp.service.impl.m7;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.dto.m2.DeptBaseInfoDTO;
import cn.edu.hebeu.smbp.dto.m7.ReportRange;
import cn.edu.hebeu.smbp.dto.m7.RevenueGroup;
import cn.edu.hebeu.smbp.mapper.m7.ReportMapper;
import cn.edu.hebeu.smbp.service.m2.BaseDataQueryApi;
import cn.edu.hebeu.smbp.vo.m7.ExportRow;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Advice;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Trend;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportServiceTest {
    final ReportMapper mapper = mock();
    final BaseDataQueryApi base = mock();
    final ReportService service = new ReportService(mapper, base);
    final ForecastService forecasts = new ForecastService(mapper);
    final LocalDate day = LocalDate.of(2026, 12, 16);
    final ReportRange range = new ReportRange(day, day);
    final BigDecimal zero = new BigDecimal("0.00");
    final RevenueGroup refund = new RevenueGroup(2L, 7L, 3, 1, 0, zero, 1, new BigDecimal("25.00"));

    @Test
    void refundOnlyDayAndEmployeeScope() {
        when(mapper.revenue(new ReportRange.Window(day.atStartOfDay(), day.plusDays(1).atStartOfDay(), 7L)))
                .thenReturn(List.of(refund));
        var daily = service.daily(day, 7L).summary();
        assertEquals(0, daily.payCount());
        assertEquals(1, daily.refundCount());
        assertEquals(new BigDecimal("-25.00"), daily.netIncome());
        assertEquals(zero, service.daily(day, 8L).summary().netIncome());
    }

    @Test
    void dashboardIncludesOnlineAndInactiveDepartmentsAndZeroDenominator() {
        when(base.getDeptStatsSummary()).thenReturn(List.of(
                new DeptBaseInfoDTO(2L, "a", "内科", 1, 1), new DeptBaseInfoDTO(3L, "b", "外科", 1, 0)));
        when(mapper.visits(any())).thenReturn(List.of(new ReportMapper.Visits(2L, 5)));
        var online = new RevenueGroup(2L, null, 1, 2, 1, new BigDecimal("100.00"), 0, zero);
        var cash = new RevenueGroup(2L, 7L, 2, 1, 1, new BigDecimal("200.00"), 0, zero);
        when(mapper.revenue(range.window(null, false))).thenReturn(List.of(online, cash, refund), List.of(refund));
        var result = service.dashboard(range);
        assertEquals(new BigDecimal("275.00"), result.summary().netIncome());
        assertEquals(5, result.departments().get(0).visits());
        assertEquals(zero, result.departments().get(1).summary().netIncome());
        assertNull(result.cashiers().get(0).cashierId());
        assertEquals(new BigDecimal("175.00"), result.cashiers().get(1).summary().netIncome());
        assertEquals(new BigDecimal("33.33"), result.payMethods().get(0).percentage());
        assertEquals(new BigDecimal("66.67"), result.bizTypes().get(1).percentage());
        assertEquals(zero, service.dashboard(range).payMethods().get(0).percentage());
    }

    @Test
    void inclusiveLimitsAndReversedDates() {
        for (var invalid : List.of(new ReportRange(day, day.minusDays(1)), new ReportRange(day, day.plusDays(90)))) {
            assertEquals(ErrorCode.QUERY_OR_EXPORT_EXCEEDED,
                    assertThrows(BizException.class, () -> service.export(invalid, null)).getErrorCode());
        }
        verifyNoInteractions(mapper);
        when(mapper.exportRows(any())).thenReturn(Collections.nCopies(10000, new ExportRow()));
        assertEquals(10000, service.export(new ReportRange(day, day.plusDays(89)), null).size());
    }

    @Test
    void forecastLinearTrendAndAdviceWindow() {
        var history = IntStream.rangeClosed(1, 7).mapToObj(i ->
                new Trend(day.plusDays(i - 7), BigDecimal.valueOf(i * 10L).setScale(2), i)).toList();
        when(mapper.history(new ReportRange.Window(day.minusDays(6).atStartOfDay(), day.plusDays(1).atStartOfDay(), null)))
                .thenReturn(history);
        when(mapper.advice(day.minusDays(29).atStartOfDay(), day.plusDays(1).atStartOfDay(), 1, 1))
                .thenReturn(new Advice(3, 4, 5));
        var result = forecasts.forecast(day);
        assertEquals(history, result.history());
        assertEquals(4, result.advice().rechargeNeeded());
        for (int d = 1; d <= 7; d++) {
            assertEquals(new Trend(day.plusDays(d), BigDecimal.valueOf((7 + d) * 10L).setScale(2), 7 + d),
                    result.forecast().get(d - 1));
        }
    }

    @Test
    void emptyMissingDaysAndNegativeTrend() {
        var empty = forecasts.forecast(day);
        assertEquals(7, empty.history().size());
        assertEquals(7, empty.forecast().size());
        assertTrue(empty.forecast().stream().allMatch(t -> t.netIncome().equals(zero) && t.visits() == 0));
        when(mapper.history(any())).thenReturn(List.of(new Trend(day.minusDays(6), BigDecimal.TEN, 30),
                new Trend(day, new BigDecimal("-1.00"), 0)));
        var sparse = forecasts.forecast(day);
        assertEquals(new Trend(day.minusDays(5), zero, 0), sparse.history().get(1));
        assertEquals(new BigDecimal("-1.00"), sparse.history().get(6).netIncome());
        assertEquals(new Trend(day.plusDays(1), zero, 0), sparse.forecast().get(0));
    }
}
