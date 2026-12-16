package cn.edu.hebeu.smbp.mapper.m3;

import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RegistrationReadMapper {
    RegistrationSnapshot basic(@Param("id") Long id);

    RegistrationBillingSnapshot billing(@Param("id") Long id);
}
