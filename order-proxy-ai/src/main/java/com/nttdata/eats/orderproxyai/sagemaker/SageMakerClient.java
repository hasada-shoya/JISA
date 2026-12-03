package com.nttdata.eats.orderproxyai.sagemaker;

/**
 * SageMaker クライアントインターフェース。
 * IAM: sagemaker:InvokeEndpoint
 * VPCE: SageMakerRuntimeVpce (cfn-template.yaml lines 420-435)
 * TODO: REQ-009 各注文候補の配達時間予測に使用
 */
public interface SageMakerClient {

    /**
     * 配達時間予測を実行する。
     * @param input 推論入力（店舗位置・配達先位置・注文内容など）
     * @return 予測配達時間（分）
     * TODO: REQ-009 入力スキーマをLL設計で確定（SageMaker推論入力仕様）
     */
    int predictDeliveryTime(Object input);
}
