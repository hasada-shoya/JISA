package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** TODO: REQ-001 飲食店一覧取得 */
public interface RestaurantRepository extends JpaRepository<RestaurantEntity, String> {

    List<RestaurantEntity> findByStatus(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RestaurantEntity r where r.restaurantId = :restaurantId")
    Optional<RestaurantEntity> findByRestaurantIdForUpdate(@Param("restaurantId") String restaurantId);

        @Query("""
                        SELECT r
                        FROM RestaurantEntity r
                        WHERE r.status = :status
                            AND (
                                LOWER(r.restaurantName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(COALESCE(r.address, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR EXISTS (
                                    SELECT p.productId
                                    FROM ProductEntity p
                                    WHERE p.restaurantId = r.restaurantId
                                        AND LOWER(p.productName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                )
                            )
                        ORDER BY r.restaurantName
                        """)
        List<RestaurantEntity> searchByStatusAndKeyword(
                        @Param("status") String status, @Param("keyword") String keyword);

    Optional<RestaurantEntity> findByCognitoSub(String cognitoSub);
}
