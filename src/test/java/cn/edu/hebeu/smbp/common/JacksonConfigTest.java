package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.config.JacksonConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JacksonConfigTest {

    static class SampleTimeDTO {
        public LocalDate workDate;
        public LocalDateTime paidAt;
    }

    @Test
    void serializesAndDeserializesLocalDateAndLocalDateTimeInStandardFormat() throws Exception {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JacksonConfig().jackson2ObjectMapperBuilderCustomizer().customize(builder);
        ObjectMapper mapper = builder.build();

        SampleTimeDTO dto = new SampleTimeDTO();
        dto.workDate = LocalDate.of(2026, 12, 16);
        dto.paidAt = LocalDateTime.of(2026, 12, 16, 14, 30, 5);

        String json = mapper.writeValueAsString(dto);
        assertEquals("{\"workDate\":\"2026-12-16\",\"paidAt\":\"2026-12-16 14:30:05\"}", json);

        SampleTimeDTO parsed = mapper.readValue(json, SampleTimeDTO.class);
        assertEquals(dto.workDate, parsed.workDate);
        assertEquals(dto.paidAt, parsed.paidAt);
    }
}
