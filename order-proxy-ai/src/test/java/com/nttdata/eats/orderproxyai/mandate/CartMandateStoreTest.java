package com.nttdata.eats.orderproxyai.mandate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderproxyai.mandate.CartMandateStore.CartCandidate;
import com.nttdata.eats.orderproxyai.mandate.CartMandateStore.CartItem;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class CartMandateStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private CartMandateStore store;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        store = new CartMandateStore(redisTemplate, 900);
    }

    @Test
    void should_saveCandidate_withOwnerBoundKeyAndTtl() {
        CartCandidate candidate = candidate("USER-1");

        store.save(candidate);

        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.eq("ai-order:candidate:USER-1:CAND-1"),
                org.mockito.ArgumentMatchers.contains("\"ownerUserId\":\"USER-1\""),
                org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(900)));
    }

    @Test
    void should_returnCandidate_whenOwnerMatches() {
        CartCandidate candidate = candidate("USER-1");
        store.save(candidate);
        org.mockito.ArgumentCaptor<String> json = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(
                org.mockito.ArgumentMatchers.anyString(), json.capture(), org.mockito.ArgumentMatchers.any());
        when(valueOperations.get("ai-order:candidate:USER-1:CAND-1")).thenReturn(json.getValue());

        CartCandidate result = store.find("USER-1", "CAND-1").orElseThrow();

        assertEquals("USER-1", result.ownerUserId());
        assertEquals(1000, result.totalPt());
    }

    @Test
    void should_notReadOtherUsersCandidate() {
        when(valueOperations.get("ai-order:candidate:USER-2:CAND-1")).thenReturn(null);

        assertTrue(store.find("USER-2", "CAND-1").isEmpty());
    }

    private CartCandidate candidate(String ownerUserId) {
        return new CartCandidate(
                "CAND-1",
                ownerUserId,
                "STORE-7",
                List.of(new CartItem("ITEM-1", "カレー", 1000, 1, "curry")),
                1000,
                30,
                OffsetDateTime.parse("2026-08-10T09:00:00+09:00"));
    }
}