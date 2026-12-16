package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.exception.BizException;
import cn.edu.hebeu.smbp.common.exception.ErrorCode;
import cn.edu.hebeu.smbp.common.exception.GlobalExceptionHandler;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    static class BodyReq {
        @NotBlank(message = "姓名不能为空")
        public String fullName;
    }

    @RestController
    static class TestController {
        @PostMapping("/test/valid")
        public String valid(@Valid @RequestBody BodyReq req) {
            return req.fullName;
        }

        @GetMapping("/test/biz")
        public String biz() {
            throw new BizException(ErrorCode.RESOURCE_INSUFFICIENT, "余号不足");
        }

        @GetMapping("/test/dup")
        public String dup() {
            throw new DuplicateKeyException("Duplicate entry '110101199001011234' for key 'uk_patient_id_card'");
        }

        @GetMapping("/test/notfound")
        public String notFound() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/api/v1/notices");
        }
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void translatesValidationErrorTo400And1001() throws Exception {
        mockMvc.perform(post("/test/valid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void translatesBizExceptionToExactStatusAndCode() throws Exception {
        mockMvc.perform(get("/test/biz"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(2005))
                .andExpect(jsonPath("$.message").value("余号不足"));
    }

    @Test
    void translatesDuplicateKeyWithoutExposingRawValue() throws Exception {
        mockMvc.perform(get("/test/dup"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(1005))
                .andExpect(jsonPath("$.message").value("数据已存在或存在并发重复提交"));
    }

    @Test
    void translatesNoResourceFoundTo404And1004() throws Exception {
        mockMvc.perform(get("/test/notfound"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(1004));
    }
}
