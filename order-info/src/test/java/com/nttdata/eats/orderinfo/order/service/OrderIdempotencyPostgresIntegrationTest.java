package com.nttdata.eats.orderinfo.order.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.nttdata.eats.orderinfo.order.dto.CreateOrderRequest;
import com.nttdata.eats.orderinfo.order.dto.CreateOrderResponse;
import com.nttdata.eats.orderinfo.order.entity.ProductEntity;
import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.repository.OrderRepository;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.sqs.DeliverySelectionQueueSender;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(DefaultOrderService.class)
@EnabledIfSystemProperty(named = "postgres.integration", matches = "true")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderIdempotencyPostgresIntegrationTest {

    @Autowired private DefaultOrderService orderService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockBean private DeliverySelectionQueueSender queueSender;
    @MockBean private RedisTemplate<String, Object> redisTemplate;

    @DynamicPropertySource
    static void postgresProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:postgresql://localhost:"
            + System.getProperty("postgres.port") + "/eats");
        registry.add("spring.datasource.username", () -> System.getProperty("postgres.user"));
        registry.add("spring.datasource.password", () -> System.getProperty("postgres.password"));
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("delete from order_items");
        jdbcTemplate.update("delete from orders");
        jdbcTemplate.update("delete from products");
        jdbcTemplate.update("delete from restaurants");
    }

    @Test
    void should_createOneOrderAndDecrementStockOnce_forConcurrentSameKey() throws Exception {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId("STORE-1");
        restaurant.setRestaurantName("テスト店舗");
        restaurant.setStatus("ACTIVE");
        restaurantRepository.saveAndFlush(restaurant);

        LocalDateTime now = LocalDateTime.now();
        ProductEntity product = new ProductEntity();
        product.setProductId("ITEM-1");
        product.setRestaurantId("STORE-1");
        product.setProductName("テスト商品");
        product.setUnitPrice(BigDecimal.valueOf(1000));
        product.setStockQuantity(10);
        product.setAvailableFlag(true);
        product.setMenuTypeHeavy(0);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productRepository.saveAndFlush(product);

        CreateOrderRequest request = new CreateOrderRequest(
                "STORE-1",
                "points",
                "東京都千代田区1-1",
                35.0,
                139.0,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("ITEM-1", 1)));
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<CreateOrderResponse> first = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-1", request, "KEY-1");
            });
            Future<CreateOrderResponse> second = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-1", request, "KEY-1");
            });
            start.countDown();

            assertThat(first.get().orderId()).isEqualTo(second.get().orderId());
        }

        assertThat(orderRepository.count()).isEqualTo(1);
        assertThat(stockQuantity("ITEM-1")).isEqualTo(9);
    }

    @Test
    void should_queueBothOrders_forConcurrentDifferentConsumersAtSameRestaurant() throws Exception {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId("STORE-1");
        restaurant.setRestaurantName("テスト店舗");
        restaurant.setStatus("ACTIVE");
        restaurantRepository.saveAndFlush(restaurant);

        LocalDateTime now = LocalDateTime.now();
        ProductEntity product = new ProductEntity();
        product.setProductId("ITEM-1");
        product.setRestaurantId("STORE-1");
        product.setProductName("テスト商品");
        product.setUnitPrice(BigDecimal.valueOf(1000));
        product.setStockQuantity(10);
        product.setAvailableFlag(true);
        product.setMenuTypeHeavy(0);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productRepository.saveAndFlush(product);

        CreateOrderRequest request = new CreateOrderRequest(
                "STORE-1",
                "points",
                "東京都千代田区1-1",
                35.0,
                139.0,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest("ITEM-1", 1)));
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<CreateOrderResponse> first = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-1", request, "KEY-1");
            });
            Future<CreateOrderResponse> second = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-2", request, "KEY-2");
            });
            start.countDown();

            assertThat(first.get().orderId()).isNotBlank();
            assertThat(second.get().orderId()).isNotBlank();
        }

        assertThat(orderRepository.count()).isEqualTo(2);
        assertThat(stockQuantity("ITEM-1")).isEqualTo(8);
    }

    @Test
    void should_createBothOrders_forConcurrentDifferentRestaurants() throws Exception {
        saveRestaurantAndProduct("STORE-1", "ITEM-1");
        saveRestaurantAndProduct("STORE-2", "ITEM-2");
        CreateOrderRequest firstRequest = request("STORE-1", "ITEM-1");
        CreateOrderRequest secondRequest = request("STORE-2", "ITEM-2");
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<CreateOrderResponse> first = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-1", firstRequest, "KEY-1");
            });
            Future<CreateOrderResponse> second = executor.submit(() -> {
                start.await();
                return orderService.createOrder("USER-2", secondRequest, "KEY-2");
            });
            start.countDown();

            assertThat(first.get().orderId()).isNotBlank();
            assertThat(second.get().orderId()).isNotBlank();
        }

        assertThat(orderRepository.count()).isEqualTo(2);
        assertThat(stockQuantity("ITEM-1")).isEqualTo(9);
        assertThat(stockQuantity("ITEM-2")).isEqualTo(9);
    }

    private int stockQuantity(String productId) {
        return jdbcTemplate.queryForObject(
                "select stock_quantity from products where product_id = ?",
                Integer.class,
                productId);
    }

    private void saveRestaurantAndProduct(String restaurantId, String productId) {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(restaurantId);
        restaurant.setRestaurantName("テスト店舗" + restaurantId);
        restaurant.setStatus("ACTIVE");
        restaurantRepository.saveAndFlush(restaurant);

        LocalDateTime now = LocalDateTime.now();
        ProductEntity product = new ProductEntity();
        product.setProductId(productId);
        product.setRestaurantId(restaurantId);
        product.setProductName("テスト商品" + productId);
        product.setUnitPrice(BigDecimal.valueOf(1000));
        product.setStockQuantity(10);
        product.setAvailableFlag(true);
        product.setMenuTypeHeavy(0);
        product.setCreatedAt(now);
        product.setUpdatedAt(now);
        productRepository.saveAndFlush(product);
    }

    private CreateOrderRequest request(String restaurantId, String productId) {
        return new CreateOrderRequest(
                restaurantId,
                "points",
                "東京都千代田区1-1",
                35.0,
                139.0,
                30,
                List.of(new CreateOrderRequest.OrderItemRequest(productId, 1)));
    }
}