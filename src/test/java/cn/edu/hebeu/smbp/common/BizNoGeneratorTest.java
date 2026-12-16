package cn.edu.hebeu.smbp.common;

import cn.edu.hebeu.smbp.common.util.BizNoGenerator;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BizNoGeneratorTest {

    @Test
    void generatesAllPrefixesWithinDbColumnLimitAndUnique() {
        List<String> prefixes = List.of(
                BizNoGenerator.REG,
                BizNoGenerator.EXAM,
                BizNoGenerator.RX,
                BizNoGenerator.PAY,
                BizNoGenerator.REF,
                BizNoGenerator.CARD,
                BizNoGenerator.TXN
        );

        Set<String> seen = new HashSet<>();
        for (String prefix : prefixes) {
            for (int i = 0; i < 10; i++) {
                String no = BizNoGenerator.nextNo(prefix);
                assertTrue(no.startsWith(prefix));
                assertTrue(no.length() <= 32);
                assertTrue(seen.add(no));
            }
        }
        assertEquals(70, seen.size());
    }
}
