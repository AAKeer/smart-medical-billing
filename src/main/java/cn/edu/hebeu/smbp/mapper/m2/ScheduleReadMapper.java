package cn.edu.hebeu.smbp.mapper.m2;

import cn.edu.hebeu.smbp.dto.m2.ScheduleSlotSnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface ScheduleReadMapper {
    ScheduleSlotSnapshot snapshot(@Param("id") Long id);

    List<ScheduleSlotSnapshot> available(@Param("deptId") Long deptId, @Param("workDate") LocalDate workDate,
                                         @Param("doctorId") Long doctorId, @Param("today") LocalDate today,
                                         @Param("open") int open);

    boolean hasPending(@Param("doctorId") Long doctorId, @Param("unpaid") int unpaid,
                       @Param("waiting") int waiting);

    Long activeDoctor(@Param("id") Long id, @Param("enabled") int enabled, @Param("role") String role);
}
