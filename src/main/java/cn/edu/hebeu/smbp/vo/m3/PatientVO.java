package cn.edu.hebeu.smbp.vo.m3;

import cn.edu.hebeu.smbp.entity.Patient;
import java.time.LocalDate;

import static cn.edu.hebeu.smbp.common.util.DesensitizeUtil.*;

public record PatientVO(Long patientId, String fullName, Integer gender, String idCard, String phone,
                        LocalDate birthDate, Integer insuranceType, boolean bound) {
    public static PatientVO from(Patient patient) {
        return new PatientVO(patient.getPatientId(), maskName(patient.getFullName()), patient.getGender(),
                maskIdCard(patient.getIdCard()), maskPhone(patient.getPhone()), patient.getBirthDate(),
                patient.getInsuranceType(), patient.getUserId() != null);
    }
}
