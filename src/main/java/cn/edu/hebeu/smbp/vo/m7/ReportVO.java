package cn.edu.hebeu.smbp.vo.m7;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ReportVO {
    private ReportVO() {}

    public record Summary(long payCount, BigDecimal paidAmount, long refundCount,
                          BigDecimal refundAmount, BigDecimal netIncome) {}

    public record Daily(LocalDate date, Long cashierId, Summary summary) {}

    public record Department(Long deptId, String deptName, long visits, Summary summary) {}

    public record Cashier(Long cashierId, Summary summary) {}

    public record Share(Integer code, BigDecimal percentage, Summary summary) {}

    public record Dashboard(Summary summary, List<Department> departments, List<Cashier> cashiers,
                            List<Share> payMethods, List<Share> bizTypes) {}

    public record Trend(LocalDate date, BigDecimal netIncome, long visits) {}

    public record Advice(long cardReady, long rechargeNeeded, long otherPayment) {}

    public record Forecast(List<Trend> history, List<Trend> forecast, Advice advice) {}
}
