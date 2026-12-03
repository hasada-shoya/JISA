package com.nttdata.eats.orderinfo.order.cache;

import com.nttdata.eats.orderinfo.order.dto.EstimateDeliveryResponse;
import com.nttdata.eats.orderinfo.sagemaker.DeliveryEstimateInferenceRequest;
import java.util.Optional;

/**
 * 配達時間予測キャッシュサービス。
 * 同一店舗・配送先・時刻で5分以内なら結果をキャッシュ。
 * REQ-003: 5分程度のキャッシュで推論結果を再利用
 */
public interface DeliveryEstimateCacheService {

    /**
     * キャッシュキーを生成する。
    * キー: モデル入力 + endpoint名 + 5分単位のタイムバケットのSHA-256
     *
    * @param request SageMaker推論入力
     * @return キャッシュキー
     */
    String generateCacheKey(DeliveryEstimateInferenceRequest request);

    /**
     * キャッシュから予測値を取得する。
     *
     * @param key キャッシュキー
     * @return キャッシュされた予測レスポンス
     */
    Optional<EstimateDeliveryResponse> get(String key);

    /**
     * キャッシュに予測値を格納する。
     * TTL: 5分
     *
     * @param key キャッシュキー
     * @param value キャッシュ値
     */
    void set(String key, EstimateDeliveryResponse value);
}
