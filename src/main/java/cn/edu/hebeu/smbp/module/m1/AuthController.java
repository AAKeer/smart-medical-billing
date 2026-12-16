package cn.edu.hebeu.smbp.module.m1;

import cn.edu.hebeu.smbp.common.aspect.AntiRepeat;
import cn.edu.hebeu.smbp.common.result.Result;
import cn.edu.hebeu.smbp.common.security.SecurityContextUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;

    public record LoginRequest(@NotBlank @Size(max = 50) String username, @NotBlank String password) {}
    public record UpdatePwdReq(@NotBlank String oldPassword, @NotBlank String newPassword) {}
    public record LoginVO(String token, Long userId, String username, String roleCode,
                          Long empId, Long patientId, String fullName) {}

    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginRequest req) {
        return Result.ok(auth.login(req));
    }

    @PutMapping("/password")
    @PreAuthorize("isAuthenticated()")
    @AntiRepeat(biz = "password", key = "T(cn.edu.hebeu.smbp.common.security.SecurityContextUtil).getCurrentUserId()")
    public Result<Void> password(@Valid @RequestBody UpdatePwdReq req) {
        auth.updatePassword(SecurityContextUtil.getCurrentUserId(), req);
        return Result.ok();
    }
}
