package com.nttdata.eats.orderproxyai.mandate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 認証主体に束縛したCartMandate候補をRedisへTTL付きで保存する。 */
@Component
public class CartMandateStore {

    private static final String KEY_PREFIX = "ai-order:candidate:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public CartMandateStore(
            StringRedisTemplate redisTemplate,
            @Value("${CART_MANDATE_TTL_SECONDS:900}") long ttlSeconds) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    public void save(CartCandidate candidate) {
        requireValid(candidate);
        try {
            redisTemplate.opsForValue().set(
                    key(candidate.ownerUserId(), candidate.candidateId()),
                    objectMapper.writeValueAsString(candidate),
                    ttl);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("CartMandate候補の保存に失敗しました。", ex);
        }
    }

    public Optional<CartCandidate> find(String ownerUserId, String candidateId) {
        String value = redisTemplate.opsForValue().get(key(ownerUserId, candidateId));
        if (value == null) {
            return Optional.empty();
        }
        try {
            CartCandidate candidate = objectMapper.readValue(value, CartCandidate.class);
            if (!ownerUserId.equals(candidate.ownerUserId())) {
                return Optional.empty();
            }
            return Optional.of(candidate);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("CartMandate候補の読込に失敗しました。", ex);
        }
    }

    public void delete(String ownerUserId, String candidateId) {
        redisTemplate.delete(key(ownerUserId, candidateId));
    }

    private String key(String ownerUserId, String candidateId) {
        if (ownerUserId == null || ownerUserId.isBlank() || candidateId == null || candidateId.isBlank()) {
            throw new IllegalArgumentException("ownerUserIdとcandidateIdは必須です。");
        }
        return KEY_PREFIX + ownerUserId + ":" + candidateId;
    }

    private void requireValid(CartCandidate candidate) {
        if (candidate == null || candidate.items() == null || candidate.items().isEmpty()) {
            throw new IllegalArgumentException("CartMandate候補と品目は必須です。");
        }
        key(candidate.ownerUserId(), candidate.candidateId());
    }

    public record CartCandidate(
            String candidateId,
            String ownerUserId,
            String merchantId,
            List<CartItem> items,
            long totalPt,
            int predictedDeliveryMinutes,
            OffsetDateTime createdAt) {}

    public record CartItem(
            String itemId,
            String name,
            long unitPrice,
            int quantity,
            String category) {}
}