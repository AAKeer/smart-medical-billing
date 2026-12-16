package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.util.DesensitizeUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DesensitizeUtilTest {

    @Test
    void maskNameHandlesAllLengths() {
        assertNull(DesensitizeUtil.maskName(null));
        assertEquals("", DesensitizeUtil.maskName(""));
        assertEquals("*", DesensitizeUtil.maskName("张"));
        assertEquals("张*", DesensitizeUtil.maskName("张三"));
        assertEquals("张*丰", DesensitizeUtil.maskName("张三丰"));
        assertEquals("欧**娜", DesensitizeUtil.maskName("欧阳娜娜"));
    }

    @Test
    void maskPhoneHandlesNormalAndShort() {
        assertNull(DesensitizeUtil.maskPhone(null));
        assertEquals("138****0000", DesensitizeUtil.maskPhone("13800000000"));
        assertEquals("****", DesensitizeUtil.maskPhone("1234"));
    }

    @Test
    void maskIdCardHandles18Digits() {
        assertNull(DesensitizeUtil.maskIdCard(null));
        assertEquals("110***********1234", DesensitizeUtil.maskIdCard("110101199001011234"));
    }
}
