package com.nttdata.eats.deliveryselection.selection.repository;

import com.nttdata.eats.deliveryselection.selection.entity.CourierLocationEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 配達員固定基準位置の読み取りリポジトリ。 */
public interface CourierLocationRepository extends JpaRepository<CourierLocationEntity, String> {

    List<CourierLocationEntity> findByCourierUserIdIn(Collection<String> courierUserIds);
}