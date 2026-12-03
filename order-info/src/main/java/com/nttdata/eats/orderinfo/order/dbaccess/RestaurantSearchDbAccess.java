package com.nttdata.eats.orderinfo.order.dbaccess;

import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;

@Repository
public class RestaurantSearchDbAccess {

    private final EntityManager entityManager;

    public RestaurantSearchDbAccess(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public List<RestaurantEntity> searchByStatusAndKeyword(String status, String keyword) {
        String sql = "SELECT r.* "
                + "FROM restaurants r "
                + "WHERE r.status = :status "
                + "AND ("
                + "LOWER(r.restaurant_name) LIKE LOWER(:keyword) "
                + "OR LOWER(COALESCE(r.address, '')) LIKE LOWER(:keyword) "
                + "OR EXISTS ("
                + "SELECT 1 FROM products p "
                + "WHERE p.restaurant_id = r.restaurant_id "
                + "AND LOWER(p.product_name) LIKE LOWER(:keyword)"
                + ")"
                + ") "
                + "ORDER BY r.restaurant_name";

        return entityManager
                .createNativeQuery(sql, RestaurantEntity.class)
                .setParameter("status", status)
                .setParameter("keyword", "%" + keyword + "%")
                .getResultList();
    }
}