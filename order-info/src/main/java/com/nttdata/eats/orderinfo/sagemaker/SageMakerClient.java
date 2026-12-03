package com.nttdata.eats.orderinfo.sagemaker;

import java.util.concurrent.TimeoutException;

/**
 * SageMaker 呼び出しクライアントインターフェース。
 * REQ-003: 配達時間予測エンドポイント呼び出し
 */
public interface SageMakerClient {

    /**
     * SageMaker エンドポイントを呼び出して予測配達時間（分）を取得する。
     *
     * @param payload JSON 形式の入力ペイロード
     * @return 予測配達時間（分）
     * @throws TimeoutException API Gateway タイムアウト以前に、order-info 内部で invoke 打ち切り
     * @throws RuntimeException SDK 例外（5xx, SDK error）等
     */
    int invokeEndpoint(String payload) throws TimeoutException;
}
