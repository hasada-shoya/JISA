package com.nttdata.eats.deliveryapp.common.api;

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

/**
 * Redis キャッシュ設定。
 * delivery-app 用キャッシュ機構（GET /api/delivery-app/assignments）。
 * - キー: delivery:courier:{user_id}
 * - TTL: 60 秒
 * - 環境変数: CACHE_ENDPOINT（例: redis.example.com:6379）、デフォルト 6379
 */
@Configuration
public class RedisConfig {

    @Value("${CACHE_ENDPOINT:localhost:6379}")
    private String redisEndpoint;

    /**
     * Redis 接続ファクトリを構成。
     * CACHE_ENDPOINT 環境変数から host:port を抽出し、Lettuce コネクションプール経由でアクセス。
     */
    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        String[] parts = redisEndpoint.split(":");
        String host = parts[0];
        int port = parts.length > 1 ? Integer.parseInt(parts[1]) : 6379;

        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
        // ElastiCache は転送中暗号化(TLS)必須
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
                .useSsl()
                .build();
        return new LettuceConnectionFactory(config, clientConfig);
    }

    /**
     * RedisTemplate を構成。
     * - キー：StringRedisSerializer（文字列）
     * - 値：GenericJackson2JsonRedisSerializer（JSON 形式、型情報を含む）
     * - delivery_candidates / orders 照会結果をキャッシュ
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        StringRedisSerializer keySerializer = new StringRedisSerializer();
        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer();

        template.setKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashKeySerializer(keySerializer);
        template.setHashValueSerializer(valueSerializer);

        template.afterPropertiesSet();
        return template;
    }
}
