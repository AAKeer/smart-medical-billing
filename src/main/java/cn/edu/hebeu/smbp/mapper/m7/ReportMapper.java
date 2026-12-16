package cn.edu.hebeu.smbp.mapper.m7;

import cn.edu.hebeu.smbp.dto.m7.ReportRange.Window;
import cn.edu.hebeu.smbp.dto.m7.RevenueGroup;
import cn.edu.hebeu.smbp.vo.m7.ExportRow;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Advice;
import cn.edu.hebeu.smbp.vo.m7.ReportVO.Trend;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface ReportMapper {
    List<RevenueGroup> revenue(Window window);

    record Visits(Long deptId, long visits) {}

    List<Visits> visits(Window window);

    List<ExportRow> exportRows(Window window);

    List<Trend> history(Window window);

    Advice advice(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                  @Param("paid") int paid, @Param("normal") int normal);
}
