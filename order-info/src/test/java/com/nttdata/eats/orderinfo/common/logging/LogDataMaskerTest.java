package com.nttdata.eats.orderinfo.common.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class LogDataMaskerTest {

    @Test
    void should_pseudonymizeIdentifier_withoutExposingOriginalValue() {
        String masked = LogDataMasker.pseudonymize("consumer@example.com");

        assertEquals(16, masked.length());
        assertFalse(masked.contains("consumer"));
        assertFalse(masked.contains("@"));
    }

    @Test
    void should_maskIpAddress_whenIpv4IsProvided() {
        assertEquals("192.0.2.0", LogDataMasker.maskIpAddress("192.0.2.123"));
    }
}