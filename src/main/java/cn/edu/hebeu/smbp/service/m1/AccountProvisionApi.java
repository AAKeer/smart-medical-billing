package cn.edu.hebeu.smbp.service.m1;

/**
 * INT-M1-01：M1 向 M3 提供的患者建号契约（按 role_code='PATIENT' 动态查库写入 sys_user）。
 */
public interface AccountProvisionApi {

    Long createPatientAccount(String username, String rawPassword);
}
