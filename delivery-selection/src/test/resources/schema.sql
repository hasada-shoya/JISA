-- REQ-010 H2 テスト用スキーマ

CREATE TABLE IF NOT EXISTS restaurants (
    restaurant_id VARCHAR(64) PRIMARY KEY,
    cognito_sub VARCHAR(255) UNIQUE,
    restaurant_name VARCHAR(255) NOT NULL,
    address VARCHAR(512) NOT NULL,
    store_lat DOUBLE NOT NULL,
    store_lon DOUBLE NOT NULL,
    main_category VARCHAR(64) NOT NULL,
    store_category VARCHAR(64) NOT NULL,
    store_avg_prep_time INT NOT NULL,
    is_chain_store INT NOT NULL DEFAULT 0,
    area_code VARCHAR(16) NOT NULL DEFAULT 'others',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_restaurants_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_restaurants_prep_time CHECK (store_avg_prep_time >= 0),
    CONSTRAINT chk_restaurants_chain CHECK (is_chain_store IN (0, 1)),
    CONSTRAINT chk_restaurants_area CHECK (area_code IN ('shibuya', 'minato', 'shinjuku', 'chuo', 'others'))
);

CREATE TABLE IF NOT EXISTS users (
    user_id       VARCHAR(128) NOT NULL PRIMARY KEY,
    cognito_sub   VARCHAR(255) UNIQUE,
    role          VARCHAR(32)  NOT NULL,
    display_name  VARCHAR(255),
    store_id      VARCHAR(64),
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    email         VARCHAR(255),
    CONSTRAINT fk_users_store FOREIGN KEY (store_id) REFERENCES restaurants(restaurant_id),
    CONSTRAINT chk_users_role CHECK (role IN ('consumer', 'restaurant', 'courier')),
    CONSTRAINT chk_users_store_role CHECK (
        (role = 'restaurant' AND store_id IS NOT NULL)
        OR (role IN ('consumer', 'courier') AND store_id IS NULL)
    )
);

CREATE INDEX idx_users_role_is_active ON users(role, is_active);
CREATE INDEX idx_users_store_id ON users(store_id);
CREATE UNIQUE INDEX idx_users_restaurant_store_unique ON users(store_id);

CREATE TABLE IF NOT EXISTS courier_locations (
    courier_user_id VARCHAR(128) NOT NULL PRIMARY KEY,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_courier_locations_user FOREIGN KEY (courier_user_id) REFERENCES users(user_id),
    CONSTRAINT chk_courier_locations_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_courier_locations_longitude CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE IF NOT EXISTS orders (
    order_id                 VARCHAR(64)    NOT NULL PRIMARY KEY,
    order_datetime           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumer_user_id         VARCHAR(128)   NOT NULL,
    restaurant_id            VARCHAR(64)    NOT NULL,
    selected_courier_user_id VARCHAR(128),
    status                   VARCHAR(32)    NOT NULL DEFAULT 'STORE_PENDING',
    delivery_address         VARCHAR(512)   NOT NULL,
    delivery_lat             DOUBLE         NOT NULL,
    delivery_lon             DOUBLE         NOT NULL,
    payment_method           VARCHAR(32)    NOT NULL,
    delivery_fee             DECIMAL(10,2)  NOT NULL DEFAULT 0,
    item_count               INT            NOT NULL,
    total_price              DECIMAL(10,2)  NOT NULL,
    menu_type_heavy          INT            NOT NULL DEFAULT 0,
    is_first_order           INT            NOT NULL DEFAULT 0,
    device_type              VARCHAR(16)    NOT NULL DEFAULT 'other',
    is_app_channel           INT            NOT NULL DEFAULT 0,
    estimated_delivery_minutes INT,
    delivery_time_min        DECIMAL(8,2),
    selection_request_id     VARCHAR(64),
    accepted_at              TIMESTAMP,
    selection_started_at     TIMESTAMP,
    selection_completed_at   TIMESTAMP,
    cooking_completed_at     TIMESTAMP,
    delivery_started_at      TIMESTAMP,
    delivered_at             TIMESTAMP,
    received_at              TIMESTAMP,
    cancelled_at             TIMESTAMP,
    created_at               TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_orders_status CHECK (status IN ('STORE_PENDING', 'STORE_ACCEPTED', 'DELIVERY_SELECTION_IN_PROGRESS', 'DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'RECEIVED', 'SYSTEM_CANCELLED', 'USER_CANCELLED')),
    CONSTRAINT chk_orders_payment_method CHECK (payment_method IN ('credit_card', 'cash', 'points')),
    CONSTRAINT chk_orders_delivery_lat CHECK (delivery_lat BETWEEN -90 AND 90),
    CONSTRAINT chk_orders_delivery_lon CHECK (delivery_lon BETWEEN -180 AND 180),
    CONSTRAINT chk_orders_delivery_fee CHECK (delivery_fee >= 0),
    CONSTRAINT chk_orders_item_count CHECK (item_count >= 1),
    CONSTRAINT chk_orders_total_price CHECK (total_price >= 0),
    CONSTRAINT chk_orders_menu_type_heavy CHECK (menu_type_heavy IN (0, 1)),
    CONSTRAINT chk_orders_is_first_order CHECK (is_first_order IN (0, 1)),
    CONSTRAINT chk_orders_device_type CHECK (device_type IN ('pc', 'android', 'iphone', 'other')),
    CONSTRAINT chk_orders_is_app_channel CHECK (is_app_channel IN (0, 1)),
    CONSTRAINT chk_orders_estimated_minutes CHECK (estimated_delivery_minutes IS NULL OR estimated_delivery_minutes >= 0),
    CONSTRAINT chk_orders_delivery_time CHECK (delivery_time_min IS NULL OR delivery_time_min >= 0),
    CONSTRAINT fk_orders_restaurant FOREIGN KEY (restaurant_id) REFERENCES restaurants(restaurant_id)
);

CREATE TABLE IF NOT EXISTS delivery_candidates (
    order_id             VARCHAR(64)  NOT NULL,
    selection_request_id VARCHAR(64)  NOT NULL,
    courier_user_id      VARCHAR(128) NOT NULL,
    selection_status     VARCHAR(32)  NOT NULL DEFAULT 'CANDIDATE',
    rank                 INT          NOT NULL,
    candidate_distance_km DECIMAL(8,3) NOT NULL,
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_delivery_candidates PRIMARY KEY (selection_request_id, rank),
    CONSTRAINT fk_delivery_candidates_order FOREIGN KEY (order_id) REFERENCES orders(order_id),
    CONSTRAINT chk_delivery_candidates_status CHECK (selection_status IN ('CANDIDATE', 'ACCEPTED')),
    CONSTRAINT chk_delivery_candidates_rank CHECK (rank >= 1),
    CONSTRAINT chk_delivery_candidates_distance CHECK (candidate_distance_km >= 0)
);

CREATE INDEX idx_orders_consumer
ON orders(consumer_user_id);

CREATE INDEX idx_orders_restaurant_status
ON orders(restaurant_id, status);

CREATE INDEX idx_orders_courier_status
ON orders(selected_courier_user_id, status);

CREATE INDEX idx_orders_order_datetime
ON orders(order_datetime);

CREATE INDEX idx_delivery_candidates_order
ON delivery_candidates(order_id);

CREATE INDEX idx_delivery_candidates_courier
ON delivery_candidates(courier_user_id, selection_status);

CREATE INDEX idx_delivery_candidates_distance
ON delivery_candidates(order_id, candidate_distance_km);
