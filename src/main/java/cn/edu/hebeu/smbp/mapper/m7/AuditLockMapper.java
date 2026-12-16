package cn.edu.hebeu.smbp.mapper.m7;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface AuditLockMapper {
    @Select("SELECT pay_id FROM payment_order WHERE pay_id = #{payId} FOR UPDATE")
    Long lockPayment(@Param("payId") Long payId);
}
