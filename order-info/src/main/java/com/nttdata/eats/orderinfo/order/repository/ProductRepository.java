package com.nttdata.eats.orderinfo.order.repository;

import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** TODO: REQ-001 商品一覧取得 */
public interface ProductRepository extends JpaRepository<ProductEntity, String> {

    List<ProductEntity> findByRestaurantIdAndAvailableFlagTrue(String restaurantId);

    /**
     * 在庫を条件付きで減算する。
     * stockQuantity が減算量以上の場合のみ更新される。
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE ProductEntity p
               SET p.stockQuantity = p.stockQuantity - :quantity,
                   p.updatedAt = :updatedAt
             WHERE p.productId = :productId
               AND p.stockQuantity >= :quantity
            """)
    int decrementStockIfEnough(
            @Param("productId") String productId,
            @Param("quantity") int quantity,
            @Param("updatedAt") java.time.LocalDateTime updatedAt);

    /** 注文キャンセル時に有限在庫を復元する。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE ProductEntity p
                   SET p.stockQuantity = p.stockQuantity + :quantity,
                   p.updatedAt = :updatedAt
             WHERE p.productId = :productId
            """)
    int incrementStock(
            @Param("productId") String productId,
            @Param("quantity") int quantity,
            @Param("updatedAt") java.time.LocalDateTime updatedAt);
}
