package com.nttdata.eats.restaurantapp.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.net.URI;
import java.time.Duration;

/**
 * Redis（ElastiCache）接続設定。
 * CACHE_ENDPOINT は host または host:port 形式を受け付ける。
 */
@Configuration
public class RedisConfig {

    private static final String DEFAULT_REDIS_HOST = "localhost";
    private static final int DEFAULT_REDIS_PORT = 6379;

    @Value("${CACHE_ENDPOINT:localhost:6379}")
    private String cacheEndpoint;

    @Value("${CACHE_COMMAND_TIMEOUT_MS:2000}")
    private long cacheCommandTimeoutMillis;

    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        RedisStandaloneConfiguration config = parseRedisEndpoint(cacheEndpoint);
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(cacheCommandTimeoutMillis))
                .useSsl()
                .build();
        return new LettuceConnectionFactory(config, clientConfig);
    }

    private RedisStandaloneConfiguration parseRedisEndpoint(String endpointRaw) {
        String endpoint = endpointRaw == null ? "" : endpointRaw.trim();
        if (endpoint.isEmpty()) {
            return new RedisStandaloneConfiguration(DEFAULT_REDIS_HOST, DEFAULT_REDIS_PORT);
        }

        if (endpoint.startsWith("redis://") || endpoint.startsWith("rediss://")) {
            URI uri = URI.create(endpoint);
            String host = uri.getHost() == null ? DEFAULT_REDIS_HOST : uri.getHost();
            int port = uri.getPort() > 0 ? uri.getPort() : DEFAULT_REDIS_PORT;
            return new RedisStandaloneConfiguration(host, port);
        }

        String[] parts = endpoint.split(":");
        String host = parts[0];
        int port = (parts.length > 1) ? Integer.parseInt(parts[1]) : DEFAULT_REDIS_PORT;
        return new RedisStandaloneConfiguration(host, port);
    }

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer());
        template.afterPropertiesSet();
        return template;
    }
}