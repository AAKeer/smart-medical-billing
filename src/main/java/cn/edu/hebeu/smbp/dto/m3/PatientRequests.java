package cn.edu.hebeu.smbp.dto.m3;

import jakarta.validation.constraints.*;
import jakarta.validation.groups.Default;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

public final class PatientRequests {
    private PatientRequests() {}

    public interface OnCreate extends Default {}

    @Getter
    @Setter
    public static class Profile {
        @NotBlank(groups = OnCreate.class)
        @Size(max = 50)
        @Pattern(regexp = "(?U)(?=.*\\S)[^*＊﹡∗•●\\p{Cc}]+", message = "姓名不能为空或包含脱敏占位符")
        private String fullName;
        @Min(0) @Max(2)
        private Integer gender;
        @NotBlank(groups = OnCreate.class)
        @Pattern(regexp = "1[0-9]{10}")
        private String phone;
        @PastOrPresent
        private LocalDate birthDate;
        @Min(0) @Max(2)
        private Integer insuranceType;
    }

    @Getter
    @Setter
    public static class Create extends Profile {
        @NotBlank @Pattern(regexp = "[0-9]{17}[0-9Xx]")
        private String idCard;
    }

    @Getter
    @Setter
    public static class Register extends Create {
        @NotBlank @Size(max = 50)
        private String username;
        @NotBlank @Size(min = 6, max = 64)
        private String password;
    }

    public record Account(@NotBlank @Size(max = 50) String username,
                          @NotBlank @Size(min = 6, max = 64) String password) {}

    public record Contact(@NotBlank @Pattern(regexp = "1[0-9]{10}") String phone) {}
}
