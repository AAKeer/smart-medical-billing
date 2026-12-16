package cn.edu.hebeu.smbp.vo.m3;

import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class RegistrationVO extends RegistrationSnapshot {
    private Integer regChannel;
    private LocalDateTime payExpireAt;
    private LocalDateTime createdAt;
}
