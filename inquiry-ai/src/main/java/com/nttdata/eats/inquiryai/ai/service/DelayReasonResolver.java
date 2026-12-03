package com.nttdata.eats.inquiryai.ai.service;

import java.util.LinkedHashMap;
import java.util.Map;
import software.amazon.awssdk.core.document.Document;

/** 注文状態を根拠に、ツール応答へ遅延理由を付与する。 */
final class DelayReasonResolver {

    Document addDelayReason(Document result) {
        if (result == null || !result.isMap()) {
            return result;
        }

        Map<String, Document> map = new LinkedHashMap<>(result.asMap());
        String status = readString(map, "status");
        if (status == null || map.containsKey("delayReason")) {
            return result;
        }

        String reason = switch (status) {
            case "STORE_PENDING", "STORE_ACCEPTED" ->
                    "店舗での受付・調理準備が完了していないため、配達員選定や配達開始まで進んでいません。";
            case "DELIVERY_SELECTION_IN_PROGRESS" ->
                    "配達員を選定中で、配達員の確定と出発が完了していません。";
            case "DELIVERY_ASSIGNED" ->
                    "配達員は確定していますが、まだ集荷または配達開始が完了していません。";
            case "COOKING_COMPLETED", "OUT_FOR_DELIVERY" -> null;
            default -> null;
        };

        if (reason != null) {
            map.put("delayReason", Document.fromString(reason));
        }
        return Document.fromMap(map);
    }

    private String readString(Map<String, Document> map, String key) {
        Document value = map.get(key);
        return value != null && value.isString() ? value.asString() : null;
    }
}
