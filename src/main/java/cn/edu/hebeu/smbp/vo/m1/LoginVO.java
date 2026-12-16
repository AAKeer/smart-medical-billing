package cn.edu.hebeu.smbp.vo.m1;

public record LoginVO(String token, Long userId, String username, String roleCode,
                      Long empId, Long patientId, String fullName) {
}
