package com.nttdata.eats.deliveryselection.selection.repository;

import java.time.LocalDateTime;

/** 候補配達員の進行中配達数と最終配達完了時刻。 */
public interface CourierDeliveryStats {

    String getCourierId();

    Long getActiveCount();

    LocalDateTime getLastDeliveredAt();
}