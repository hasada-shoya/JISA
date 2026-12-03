package com.nttdata.eats.orderinfo.order.service;

import jakarta.annotation.PreDestroy;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** 商品画像の署名付き URL を生成するサービス。 */
@Component
public class ProductImageUrlService {

    private final String bucketName;
    private final String keyPrefix;
    private final long urlExpirySeconds;
    private final S3Presigner s3Presigner;

    public ProductImageUrlService(
            @Value("${PRODUCT_IMAGES_BUCKET:}") String bucketName,
            @Value("${PRODUCT_IMAGES_PREFIX:products}") String keyPrefix,
            @Value("${PRODUCT_IMAGES_URL_EXPIRY_SECONDS:3600}") long urlExpirySeconds,
            @Value("${AWS_REGION:ap-northeast-1}") String region) {
        this.bucketName = bucketName == null ? "" : bucketName.trim();
        this.keyPrefix = normalizePrefix(keyPrefix);
        this.urlExpirySeconds = Math.max(60, urlExpirySeconds);
        if (this.bucketName.isBlank()) {
            this.s3Presigner = null;
        } else {
            this.s3Presigner = S3Presigner.builder()
                    .region(Region.of(region))
                    .serviceConfiguration(S3Configuration.builder().build())
                    .credentialsProvider(DefaultCredentialsProvider.create())
                    .build();
        }
    }

    /**
     * 商品IDから S3 画像の署名付き URL を生成する。未設定時は null を返す。
     */
    public String createPresignedGetUrl(String productId) {
        if (bucketName.isBlank() || s3Presigner == null || productId == null || productId.isBlank()) {
            return null;
        }

        String objectKey = keyPrefix + "/" + productId + ".svg";
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(urlExpirySeconds))
                .getObjectRequest(getObjectRequest)
                .build();

        return s3Presigner.presignGetObject(presignRequest).url().toString();
    }

    private String normalizePrefix(String rawPrefix) {
        if (rawPrefix == null || rawPrefix.isBlank()) {
            return "products";
        }
        return rawPrefix.replaceAll("^/+", "").replaceAll("/+$", "");
    }

    @PreDestroy
    public void close() {
        if (s3Presigner != null) {
            s3Presigner.close();
        }
    }
}