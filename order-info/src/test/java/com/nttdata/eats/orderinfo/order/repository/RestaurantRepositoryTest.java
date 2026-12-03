package com.nttdata.eats.orderinfo.order.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class RestaurantRepositoryTest {

    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private ProductRepository productRepository;

    @BeforeEach
    void setUp() {
        restaurantRepository.save(restaurant(
                "restaurant-001", "東京カレー食堂", "東京都千代田区", "ACTIVE"));
        restaurantRepository.save(restaurant(
                "restaurant-002", "港町キッチン", "神奈川県横浜市", "ACTIVE"));
        restaurantRepository.save(restaurant(
                "restaurant-003", "休業中ラーメン", "東京都新宿区", "INACTIVE"));
        productRepository.save(product("product-001", "restaurant-002", "海鮮カレー"));
        productRepository.save(product("product-002", "restaurant-003", "特製つけ麺"));
    }

    @Test
    void shouldSearchActiveRestaurantsByNameAddressOrProductName() {
        assertThat(restaurantRepository.searchByStatusAndKeyword("ACTIVE", "東京"))
                .extracting(RestaurantEntity::getRestaurantId)
                .containsExactly("restaurant-001");
        assertThat(restaurantRepository.searchByStatusAndKeyword("ACTIVE", "横浜"))
                .extracting(RestaurantEntity::getRestaurantId)
                .containsExactly("restaurant-002");
        assertThat(restaurantRepository.searchByStatusAndKeyword("ACTIVE", "海鮮"))
                .extracting(RestaurantEntity::getRestaurantId)
                .containsExactly("restaurant-002");
        assertThat(restaurantRepository.searchByStatusAndKeyword("ACTIVE", "つけ麺"))
                .isEmpty();
    }

    private RestaurantEntity restaurant(
            String restaurantId, String restaurantName, String address, String status) {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(restaurantId);
        restaurant.setRestaurantName(restaurantName);
        restaurant.setAddress(address);
        restaurant.setStatus(status);
        return restaurant;
    }

    private ProductEntity product(String productId, String restaurantId, String productName) {
        LocalDateTime now = LocalDateTime.now();
        ProductEntity product = new ProductEntity();
        product.setProductId(productId);
        product.setRestaurantId(restaurantId);
        product.setProductName(productName);
        product.setUnitPrice(BigDecimal.valueOf(1000));
        product.setStockQuantity(10);
        product.setAvailableFlag(true);
        product.setMenuTypeHeavy(0);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        return product;
    }
}