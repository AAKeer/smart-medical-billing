package cn.edu.hebeu.smbp.mapper.m6;

import org.apache.ibatis.annotations.Param;

public interface BillingReadMapper {
    Long lockRegistrationPatient(@Param("regId") Long regId);
}
