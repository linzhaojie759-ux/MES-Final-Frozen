package com.example.mes;

import com.example.mes.common.BusinessException;
import com.example.mes.dto.StrategyOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class StrategyOptionsTest {
    private final ObjectMapper mapper=new ObjectMapper();
    @Test void missingValuesUseEightDefaults() {
        var o=StrategyOptions.from(Map.of("priorityRule","ASC"));
        assertEquals("ASC",o.priorityRule()); assertEquals("EDD_ASC",o.dueDateRule());
        assertTrue(o.precedenceRequired()); assertEquals(8,o.asMap().size());
    }
    @Test void emptySnapshotUsesDefaults() { assertTrue(StrategyOptions.parse("",mapper).materialReadyRequired()); }
    @Test void nullSnapshotUsesDefaults() { assertEquals("DESC",StrategyOptions.parse(null,mapper).priorityRule()); }
    @Test void falseFlagIsPreserved() { assertFalse(StrategyOptions.from(Map.of("resourceNoOverlapRequired",false)).resourceNoOverlapRequired()); }
    @Test void rejectsMalformedSnapshot() { assertThrows(BusinessException.class,()->StrategyOptions.parse("{bad",mapper)); }
    @Test void rejectsArraySnapshot() { assertThrows(BusinessException.class,()->StrategyOptions.parse("[]",mapper)); }
    @Test void rejectsInvalidSort() { assertThrows(BusinessException.class,()->StrategyOptions.from(Map.of("priorityRule","SIDEWAYS"))); }
    @Test void rejectsStringBoolean() { assertThrows(BusinessException.class,()->StrategyOptions.from(Map.of("precedenceRequired","false"))); }
    @Test void rejectsUnknownKey() { assertThrows(BusinessException.class,()->StrategyOptions.from(Map.of("oops",true))); }
}
