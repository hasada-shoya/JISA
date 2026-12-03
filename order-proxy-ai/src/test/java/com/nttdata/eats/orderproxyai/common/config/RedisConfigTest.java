package com.nttdata.eats.orderproxyai.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

class RedisConfigTest {

    private final RedisConfig redisConfig = new RedisConfig();

    @Test
    void should_enableSsl_whenRedissEndpointProvided() {
        LettuceConnectionFactory factory = (LettuceConnectionFactory)
                redisConfig.redisConnectionFactory("rediss://cache.example.com:6380");

        assertEquals("cache.example.com", factory.getHostName());
        assertEquals(6380, factory.getPort());
        assertTrue(factory.getClientConfiguration().isUseSsl());
    }

    @Test
    void should_useDefaultPortWithoutSsl_whenHostOnlyProvided() {
        LettuceConnectionFactory factory = (LettuceConnectionFactory)
                redisConfig.redisConnectionFactory("localhost");

        assertEquals("localhost", factory.getHostName());
        assertEquals(6379, factory.getPort());
        assertFalse(factory.getClientConfiguration().isUseSsl());
    }
}