package com.nttdata.eats.orderinfo.sagemaker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sagemakerruntime.SageMakerRuntimeClient;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointRequest;
import software.amazon.awssdk.services.sagemakerruntime.model.InvokeEndpointResponse;

/**
 * AWS SageMaker Runtime クライアント実装。
 * IAM: sagemaker:InvokeEndpoint (order-info TaskRole)
 * VPCE: SageMaker Runtime VPCE 経由（PrivateSubnetA/C に展開）
 * REQ-003: 配達時間予測エンドポイント呼び出し
 */
@Component
public class AwsSageMakerClient implements SageMakerClient {

    private final SageMakerRuntimeClient sageMakerRuntimeClient;
    private final String endpointName;
    private final long invokeTimeoutMillis;
    private final ObjectMapper objectMapper;

    public AwsSageMakerClient(
            @Value("${eats.sagemaker.aws-region:${AWS_REGION:ap-northeast-1}}") String region,
            @Value("${eats.sagemaker.endpoint-name:${SAGEMAKER_ENDPOINT_NAME:}}") String endpointName,
            @Value("${eats.sagemaker.invoke-timeout-ms:${SAGEMAKER_INVOKE_TIMEOUT_MS:5000}}") long invokeTimeoutMillis) {
        this.sageMakerRuntimeClient = SageMakerRuntimeClient.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
            .overrideConfiguration(config -> config
                .apiCallTimeout(Duration.ofMillis(invokeTimeoutMillis))
                .apiCallAttemptTimeout(Duration.ofMillis(invokeTimeoutMillis)))
                .build();
        this.endpointName = endpointName;
        this.invokeTimeoutMillis = invokeTimeoutMillis;
        this.objectMapper = new ObjectMapper();
    }

    /**
     * SageMaker Runtime endpoint を呼び出す。
     * タイムアウトおよび例外時は呼び出し元で処理する。
     *
     * @param payload JSON 形式の入力ペイロード（推論特徴量）
     * @return 予測配達時間（分）
     * @throws TimeoutException API Gateway タイムアウト以前に、order-info 内部で invoke 打ち切り
     * @throws RuntimeException SDK 例外（5xx, SDK error）
     */
    @Override
    public int invokeEndpoint(String payload) throws TimeoutException {
        long startTime = System.currentTimeMillis();
        
        try {
            InvokeEndpointResponse response = sageMakerRuntimeClient.invokeEndpoint(
                    InvokeEndpointRequest.builder()
                            .endpointName(endpointName)
                            .contentType("application/json")
                            .body(SdkBytes.fromUtf8String(payload))
                            .build());
            
            // タイムアウトチェック
            long elapsedMillis = System.currentTimeMillis() - startTime;
            if (elapsedMillis > invokeTimeoutMillis) {
                throw new TimeoutException("SageMaker invoke timeout exceeded");
            }
            
            // レスポンスボディを JSON パース
            String responseBody = response.body().asUtf8String();
            JsonNode responseJson = objectMapper.readTree(responseBody);
            
            // predictions[0] から予測分数を抽出
            // 現行形式: { "predictions": [{ "delivery_time_min": 28.0129, "order_id": "..." }] }
            JsonNode predictions = responseJson.path("predictions");
            if (!predictions.isArray() || predictions.isEmpty()) {
                throw new IllegalArgumentException("SageMaker response does not contain predictions");
            }

            JsonNode firstPrediction = predictions.get(0);
            double predictedMinutesValue = firstPrediction.path("delivery_time_min").asDouble(Double.NaN);
            if (Double.isNaN(predictedMinutesValue)) {
                // 旧モデル互換
                predictedMinutesValue = firstPrediction.path("predicted_minutes").asDouble(Double.NaN);
            }
            if (Double.isNaN(predictedMinutesValue)) {
                throw new IllegalArgumentException("SageMaker response does not contain delivery_time_min");
            }

            int predictedMinutes = (int) Math.round(predictedMinutesValue);
            
            if (predictedMinutes <= 0) {
                throw new IllegalArgumentException("SageMaker returned invalid prediction: " + predictedMinutesValue);
            }
            
            return predictedMinutes;
        } catch (TimeoutException e) {
            throw e;
        } catch (ApiCallTimeoutException e) {
            // AWS SDK v2 の apiCallTimeout / apiCallAttemptTimeout によるタイムアウト
            TimeoutException timeoutException = new TimeoutException("SageMaker invoke timeout (SDK ApiCallTimeoutException)");
            timeoutException.initCause(e);
            throw timeoutException;
        } catch (software.amazon.awssdk.core.exception.SdkClientException e) {
            if (e.getMessage() != null && e.getMessage().toLowerCase().contains("timeout")) {
                TimeoutException timeoutException = new TimeoutException("SageMaker invoke timeout exceeded");
                timeoutException.initCause(e);
                throw timeoutException;
            }
            throw new RuntimeException("SageMaker invoke failed: " + e.getMessage(), e);
        } catch (IOException e) {
            // JSON パース失敗
            throw new RuntimeException("SageMaker response parse error", e);
        } catch (Exception e) {
            // SDK 例外、NullPointerException 等
            throw new RuntimeException("SageMaker invoke failed: " + e.getMessage(), e);
        }
    }

    @PreDestroy
    public void close() {
        if (sageMakerRuntimeClient != null) {
            sageMakerRuntimeClient.close();
        }
    }
}
