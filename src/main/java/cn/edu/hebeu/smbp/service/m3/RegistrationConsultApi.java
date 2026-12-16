package cn.edu.hebeu.smbp.service.m3;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;

/**
 * INT-M3-01：M3 向 M4 提供的接诊校验与状态立即流转契约（消除 M3 与 M4 循环依赖）。
 */
public interface RegistrationConsultApi {

    RegistrationSnapshot getRegForConsult(Long regId, Long doctorEmpId);

    /**
     * 校验挂号单属于当前医生且处于 status=1（待就诊），并在同事务内立即置为 status=2（已就诊）。
     */
    RegistrationSnapshot startVisit(Long regId, Long doctorEmpId);

    RegistrationSnapshot getRegBasic(Long regId);
}
