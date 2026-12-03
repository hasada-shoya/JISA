package com.nttdata.eats.orderinfo.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nttdata.eats.orderinfo.order.entity.RestaurantEntity;
import com.nttdata.eats.orderinfo.order.repository.ProductRepository;
import com.nttdata.eats.orderinfo.order.repository.RestaurantRepository;
import com.nttdata.eats.orderinfo.order.service.ProductImageUrlService;
import com.nttdata.eats.orderinfo.order.dbaccess.RestaurantSearchDbAccess;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RestaurantControllerTest {

    @Mock private RestaurantRepository restaurantRepository;
    @Mock private ProductRepository productRepository;
    @Mock private ProductImageUrlService productImageUrlService;
    @Mock private RestaurantSearchDbAccess restaurantSearchDbAccess;

    private RestaurantController controller;

    @BeforeEach
    void setUp() {
        controller = new RestaurantController(
            restaurantRepository, productRepository, productImageUrlService, restaurantSearchDbAccess);
    }

    @Test
    void shouldSearchActiveRestaurantsWhenKeywordIsProvided() {
        RestaurantEntity restaurant = restaurant("restaurant-001", "カレー食堂");
        when(restaurantSearchDbAccess.searchByStatusAndKeyword("ACTIVE", "カレー"))
                .thenReturn(List.of(restaurant));

        var response = controller.getRestaurants("  カレー  ");

        assertThat(response.getBody()).hasSize(1);
        assertThat(response.getBody().getFirst().restaurantName()).isEqualTo("カレー食堂");
        assertThat(response.getBody().getFirst().acceptingOrders()).isTrue();
        verify(restaurantSearchDbAccess).searchByStatusAndKeyword("ACTIVE", "カレー");
    }

    @Test
    void shouldListAllActiveRestaurantsWhenKeywordIsBlank() {
        when(restaurantRepository.findByStatus("ACTIVE")).thenReturn(List.of());

        var response = controller.getRestaurants("  ");

        assertThat(response.getBody()).isEmpty();
        verify(restaurantRepository).findByStatus("ACTIVE");
    }

    @Test
    void shouldReturnAvailableWhenRestaurantIsActive() {
        RestaurantEntity restaurant = restaurant("restaurant-001", "カレー食堂");
        when(restaurantRepository.findById("restaurant-001")).thenReturn(java.util.Optional.of(restaurant));

        var response = controller.getAvailability("restaurant-001");

        assertThat(response.getBody().acceptingOrders()).isTrue();
    }

    private RestaurantEntity restaurant(String restaurantId, String restaurantName) {
        RestaurantEntity restaurant = new RestaurantEntity();
        restaurant.setRestaurantId(restaurantId);
        restaurant.setRestaurantName(restaurantName);
        restaurant.setStatus("ACTIVE");
        return restaurant;
    }
}