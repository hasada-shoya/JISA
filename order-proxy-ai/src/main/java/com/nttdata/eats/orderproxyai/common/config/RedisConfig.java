package com.nttdata.eats.orderproxyai.common.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/** CartMandate共有ストア用Redis接続設定。 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisConnectionFactory redisConnectionFactory(
            @Value("${CACHE_ENDPOINT:localhost:6379}") String cacheEndpoint) {
        URI endpoint = URI.create(cacheEndpoint.contains("://")
            ? cacheEndpoint
            : "redis://" + cacheEndpoint);
        RedisStandaloneConfiguration configuration = new RedisStandaloneConfiguration(
            endpoint.getHost(), endpoint.getPort() == -1 ? 6379 : endpoint.getPort());
        LettuceClientConfiguration.LettuceClientConfigurationBuilder clientConfiguration =
            LettuceClientConfiguration.builder();
        if ("rediss".equalsIgnoreCase(endpoint.getScheme())) {
            clientConfiguration.useSsl();
        }
        return new LettuceConnectionFactory(configuration, clientConfiguration.build());
    }
}