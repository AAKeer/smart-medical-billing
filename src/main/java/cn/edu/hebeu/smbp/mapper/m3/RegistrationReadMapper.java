package cn.edu.hebeu.smbp.mapper.m3;

import cn.edu.hebeu.smbp.dto.m3.RegistrationBillingSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationSnapshot;
import cn.edu.hebeu.smbp.dto.m3.RegistrationQuery;
import cn.edu.hebeu.smbp.vo.m3.RegistrationVO;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface RegistrationReadMapper {
    RegistrationSnapshot basic(@Param("id") Long id);

    RegistrationBillingSnapshot billing(@Param("id") Long id);

    boolean conflict(@Param("patientId") Long patientId, @Param("date") LocalDate date,
                     @Param("slot") int slot, @Param("exclude") Long exclude,
                     @Param("statuses") List<Integer> statuses);

    Page<RegistrationVO> search(Page<RegistrationVO> page, @Param("q") RegistrationQuery query,
                                @Param("queue") boolean queue);
}
