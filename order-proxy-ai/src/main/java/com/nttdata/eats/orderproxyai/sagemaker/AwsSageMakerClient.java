package com.nttdata.eats.orderproxyai.sagemaker;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointRequest;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointResponse;

/**
 * AWS SageMaker Runtime クライアント実装。
 * サイクル1依存（REQ-003, order-info 側責務）のため Spring Bean 登録は保留する。
 * IAM: sagemaker:InvokeEndpoint は OrderInfoTaskRole 側で利用。
 * VPCE: SageMakerRuntimeVpce (cfn-template.yaml lines 420-435)
 * Env: SAGEMAKER_ENDPOINT_NAME
 * TODO: REQ-009 入力スキーマ・エンドポイント名をLL設計で確定
 */
public class AwsSageMakerClient implements SageMakerClient {

    private static final Logger log = LoggerFactory.getLogger(AwsSageMakerClient.class);

    private final SageMakerRuntimeClient sageMakerRuntimeClient;
    private final String endpointName;

    public AwsSageMakerClient(
            @Value("${AWS_REGION:ap-northeast-1}") String region,
            @Value("${SAGEMAKER_ENDPOINT_NAME:eats-delivery-time}") String endpointName) {
        this.sageMakerRuntimeClient = SageMakerRuntimeClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
        this.endpointName = endpointName;
    }

    /**
     * {@inheritDoc}
     * TODO: REQ-009 実装（現在はスタブ）
     * SageMaker エンドポイントに推論リクエストを送信
     */
    @Override
    public int predictDeliveryTime(Object input) {
        // TODO: REQ-009 入力データのシリアライズ・エンドポイント呼び出し実装
        log.info("SageMaker 配達時間予測呼び出し（スタブ）");
        return 30; // スタブ: 30分
    }

    @PreDestroy
    public void close() {
        sageMakerRuntimeClient.close();
    }
}
