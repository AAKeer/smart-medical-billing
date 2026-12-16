package cn.edu.hebeu.smbp.controller.m7;

import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import cn.edu.hebeu.smbp.dto.m7.ReportRange;
import cn.edu.hebeu.smbp.service.impl.m7.ForecastService;
import cn.edu.hebeu.smbp.service.impl.m7.ReportService;
import cn.edu.hebeu.smbp.vo.m7.ExportRow;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.*;
import com.alibaba.excel.EasyExcel;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {
    private final ReportService reports;
    private final ForecastService forecasts;

    /**
     * 方法描述: 查询本人日结，默认当天
     * @param date 统计日期
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 日结汇总
     **/
    @GetMapping("/cashier-daily")
    @PreAuthorize("hasRole('CASHIER')")
    public Result<Daily> daily(@RequestParam(required = false) LocalDate date) {
        return Result.ok(reports.daily(date == null ? LocalDate.now() : date, SecurityContextUtil.getCurrentEmpId()));
    }

    /**
     * 方法描述: 导出本人办理的收退费流水
     * @param range 日期范围
     * @param response 文件响应
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @GetMapping("/cashier-export")
    @PreAuthorize("hasRole('CASHIER')")
    public void cashierExport(@Valid ReportRange range, HttpServletResponse response) throws IOException {
        write(response, reports.export(range, SecurityContextUtil.getCurrentEmpId()));
    }

    /**
     * 方法描述: 导出全院收退费流水
     * @param range 日期范围
     * @param response 文件响应
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: void
     **/
    @GetMapping("/admin-export")
    @PreAuthorize("hasRole('ADMIN')")
    public void adminExport(@Valid ReportRange range, HttpServletResponse response) throws IOException {
        write(response, reports.export(range, null));
    }

    private void write(HttpServletResponse response, List<ExportRow> rows) throws IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename=billing.xlsx");
        EasyExcel.write(response.getOutputStream(), ExportRow.class).autoCloseStream(false)
                .sheet("收退费流水").doWrite(rows);
    }

    /**
     * 方法描述: 查看全院营收、收费构成和科室接诊分布
     * @param range 日期范围
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 全院统计
     **/
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Dashboard> dashboard(@Valid ReportRange range) {
        return Result.ok(reports.dashboard(range));
    }

    /**
     * 方法描述: 查看未来七日净收入和接诊人次趋势
     * @author: 刘斌
     * @date: 2026/12/16 12:00
     * @return: 预测与支付建议
     **/
    @GetMapping("/forecast")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Forecast> forecast() {
        return Result.ok(forecasts.forecast(LocalDate.now()));
    }
}
