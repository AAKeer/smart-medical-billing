package cn.edu.hebeu.smbp.module.m2;

import cn.edu.hebeu.smbp.api.m2.ScheduleSlotSnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDate;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@MapperScan(basePackageClasses = ScheduleReadMapper.class, annotationClass = Mapper.class)
class ScheduleReadConfig {}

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
