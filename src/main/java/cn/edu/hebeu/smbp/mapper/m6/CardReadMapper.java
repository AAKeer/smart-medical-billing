package cn.edu.hebeu.smbp.mapper.m6;

import org.apache.ibatis.annotations.Param;

public interface CardReadMapper {
    Long lockPatient(@Param("patientId") Long patientId);
    boolean hasRefundablePayment(@Param("cardId") Long cardId);
}
