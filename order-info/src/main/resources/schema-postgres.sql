-- order-info ECS/RDS 事前作成用スキーマ (PostgreSQL)
-- application.yml の `spring.jpa.hibernate.ddl-auto=validate` で起動するため、
-- 起動前に本SQLをDBへ適用して必要テーブルを作成する。

CREATE TABLE IF NOT EXISTS restaurants (
    restaurant_id VARCHAR(64) PRIMARY KEY,
    cognito_sub VARCHAR(255),
    restaurant_name VARCHAR(255) NOT NULL,
    address VARCHAR(512) NOT NULL,
    store_lat DOUBLE PRECISION NOT NULL,
    store_lon DOUBLE PRECISION NOT NULL,
    main_category VARCHAR(64) NOT NULL,
    store_category VARCHAR(64) NOT NULL,
    store_avg_prep_time INTEGER NOT NULL,
    is_chain_store INTEGER NOT NULL DEFAULT 0,
    area_code VARCHAR(16) NOT NULL DEFAULT 'others',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_restaurants_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_restaurants_prep_time CHECK (store_avg_prep_time >= 0),
    CONSTRAINT chk_restaurants_chain CHECK (is_chain_store IN (0, 1)),
    CONSTRAINT chk_restaurants_area CHECK (area_code IN ('shibuya', 'minato', 'shinjuku', 'chuo', 'others'))
);

ALTER TABLE restaurants
    ADD COLUMN IF NOT EXISTS cognito_sub VARCHAR(255);

CREATE UNIQUE INDEX IF NOT EXISTS idx_restaurants_cognito_sub
    ON restaurants (cognito_sub);

CREATE INDEX IF NOT EXISTS idx_restaurants_status
    ON restaurants (status);

CREATE INDEX IF NOT EXISTS idx_restaurants_area_category
    ON restaurants (area_code, main_category);

CREATE TABLE IF NOT EXISTS products (
    product_id VARCHAR(64) PRIMARY KEY,
    restaurant_id VARCHAR(64) NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    unit_price NUMERIC(10, 2) NOT NULL,
    category VARCHAR(64) NOT NULL DEFAULT 'unknown',
    stock_quantity INTEGER NOT NULL DEFAULT 0,
    available_flag BOOLEAN NOT NULL DEFAULT TRUE,
    menu_type_heavy INTEGER NOT NULL DEFAULT 0,
    estimated_cooking_minutes INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_products_restaurant
        FOREIGN KEY (restaurant_id)
        REFERENCES restaurants (restaurant_id),
    CONSTRAINT chk_products_unit_price CHECK (unit_price >= 0),
    CONSTRAINT chk_products_stock_quantity CHECK (stock_quantity >= 0),
    CONSTRAINT chk_products_estimated_cooking_minutes CHECK (estimated_cooking_minutes >= 0),
    CONSTRAINT chk_products_menu_type_heavy CHECK (menu_type_heavy IN (0, 1))
);

ALTER TABLE products
    ADD COLUMN IF NOT EXISTS estimated_cooking_minutes INTEGER NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS consumer_delivery_profiles (
    consumer_user_id VARCHAR(128) PRIMARY KEY,
    default_delivery_address VARCHAR(512) NOT NULL,
    customer_lat DOUBLE PRECISION NOT NULL,
    customer_lon DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_consumer_delivery_profiles_lat CHECK (customer_lat BETWEEN -90 AND 90),
    CONSTRAINT chk_consumer_delivery_profiles_lon CHECK (customer_lon BETWEEN -180 AND 180)
);

CREATE TABLE IF NOT EXISTS orders (
    order_id VARCHAR(64) PRIMARY KEY,
    order_datetime TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumer_user_id VARCHAR(128) NOT NULL,
    restaurant_id VARCHAR(64) NOT NULL,
    selected_courier_user_id VARCHAR(128),
    status VARCHAR(32) NOT NULL DEFAULT 'STORE_PENDING',
    delivery_address VARCHAR(512) NOT NULL,
    delivery_lat DOUBLE PRECISION NOT NULL,
    delivery_lon DOUBLE PRECISION NOT NULL,
    payment_method VARCHAR(32) NOT NULL,
    delivery_fee NUMERIC(10, 2) NOT NULL DEFAULT 0,
    item_count INTEGER NOT NULL,
    total_price NUMERIC(10, 2) NOT NULL,
    menu_type_heavy INTEGER NOT NULL DEFAULT 0,
    is_first_order INTEGER NOT NULL DEFAULT 0,
    device_type VARCHAR(16) NOT NULL DEFAULT 'other',
    is_app_channel INTEGER NOT NULL DEFAULT 0,
    estimated_delivery_minutes INTEGER,
    delivery_time_min NUMERIC(8, 2),
    selection_request_id VARCHAR(64),
    idempotency_key VARCHAR(128),
    accepted_at TIMESTAMP,
    selection_started_at TIMESTAMP,
    selection_completed_at TIMESTAMP,
    cooking_completed_at TIMESTAMP,
    delivery_started_at TIMESTAMP,
    delivered_at TIMESTAMP,
    received_at TIMESTAMP,
    cancelled_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_orders_status
        CHECK (status IN ('STORE_PENDING', 'STORE_ACCEPTED', 'DELIVERY_SELECTION_IN_PROGRESS', 'DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'RECEIVED', 'SYSTEM_CANCELLED', 'USER_CANCELLED')),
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
    CONSTRAINT fk_orders_restaurant
        FOREIGN KEY (restaurant_id)
        REFERENCES restaurants (restaurant_id)
);

CREATE TABLE IF NOT EXISTS order_items (
    order_id VARCHAR(64) NOT NULL,
    line_no INTEGER NOT NULL,
    product_id VARCHAR(64) NOT NULL,
    product_name_snapshot VARCHAR(255) NOT NULL,
    unit_price_snapshot NUMERIC(10, 2) NOT NULL,
    quantity INTEGER NOT NULL,
    estimated_cooking_minutes_snapshot INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_order_items PRIMARY KEY (order_id, line_no),
    CONSTRAINT fk_order_items_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id),
    CONSTRAINT fk_order_items_product
        FOREIGN KEY (product_id)
        REFERENCES products (product_id),
    CONSTRAINT chk_order_items_quantity CHECK (quantity >= 1),
    CONSTRAINT chk_order_items_estimated_cooking_minutes CHECK (estimated_cooking_minutes_snapshot >= 0)
);

ALTER TABLE order_items
    ADD COLUMN IF NOT EXISTS estimated_cooking_minutes_snapshot INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_products_restaurant
    ON products (restaurant_id);

CREATE INDEX IF NOT EXISTS idx_consumer_delivery_profiles_lat_lon
    ON consumer_delivery_profiles (customer_lat, customer_lon);

CREATE INDEX IF NOT EXISTS idx_orders_consumer
    ON orders (consumer_user_id);

CREATE INDEX IF NOT EXISTS idx_orders_restaurant_status
    ON orders (restaurant_id, status);

CREATE INDEX IF NOT EXISTS idx_orders_courier_status
    ON orders (selected_courier_user_id, status);

CREATE INDEX IF NOT EXISTS idx_orders_order_datetime
    ON orders (order_datetime);

CREATE UNIQUE INDEX IF NOT EXISTS idx_orders_idempotency_key
    ON orders (idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE IF NOT EXISTS delivery_selection_outbox (
    event_id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    selection_request_id VARCHAR(64) NOT NULL UNIQUE,
    payload TEXT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempt_count INTEGER NOT NULL DEFAULT 0,
    available_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMP,
    CONSTRAINT fk_delivery_selection_outbox_order
        FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT chk_delivery_selection_outbox_status
        CHECK (status IN ('PENDING', 'PUBLISHED')),
    CONSTRAINT chk_delivery_selection_outbox_attempt_count
        CHECK (attempt_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_delivery_selection_outbox_pending
    ON delivery_selection_outbox (status, available_at, created_at);

CREATE TABLE IF NOT EXISTS intent_mandate (
    id VARCHAR(64) PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL,
    agent_id VARCHAR(64) NOT NULL,
    currency VARCHAR(8) NOT NULL,
    max_per_cart BIGINT NOT NULL CHECK (max_per_cart >= 0),
    allowed_merchants JSONB NOT NULL,
    allowed_categories JSONB NOT NULL,
    expiry TIMESTAMPTZ NOT NULL,
    allowed_actions JSONB NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_intent_mandate_currency CHECK (currency = 'pt'),
    CONSTRAINT chk_intent_mandate_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_intent_mandate_active_user
    ON intent_mandate (user_id)
    WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS payment_wallet (
    user_id VARCHAR(128) NOT NULL,
    currency VARCHAR(8) NOT NULL,
    balance_pt BIGINT NOT NULL CHECK (balance_pt >= 0),
    budget_pt BIGINT NOT NULL CHECK (budget_pt >= 0),
    reserved_pt BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, currency),
    CONSTRAINT chk_payment_wallet_currency CHECK (currency = 'pt'),
    CONSTRAINT chk_payment_wallet_reserved CHECK (reserved_pt >= 0 AND reserved_pt <= balance_pt)
);

CREATE TABLE IF NOT EXISTS consumer_policy_profile (
    user_id VARCHAR(128) PRIMARY KEY,
    birth_date DATE,
    age_verified BOOLEAN NOT NULL DEFAULT FALSE,
    verified_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_consumer_policy_verified
        CHECK (age_verified = FALSE OR (birth_date IS NOT NULL AND verified_at IS NOT NULL))
);

CREATE TABLE IF NOT EXISTS ai_order_execution (
    id VARCHAR(64) PRIMARY KEY,
    candidate_id VARCHAR(128) NOT NULL UNIQUE,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    user_id VARCHAR(128) NOT NULL,
    intent_mandate_id VARCHAR(64) NOT NULL REFERENCES intent_mandate (id),
    merchant_id VARCHAR(64),
    items JSONB NOT NULL,
    total_pt BIGINT NOT NULL CHECK (total_pt >= 0),
    status VARCHAR(32) NOT NULL CHECK (
        status IN ('PENDING', 'ORDER_CREATED', 'EXECUTED', 'REJECTED', 'COMPENSATION_REQUIRED')
    ),
    reject_reason VARCHAR(64),
    charged_pt BIGINT CHECK (charged_pt IS NULL OR charged_pt >= 0),
    wallet_after BIGINT CHECK (wallet_after IS NULL OR wallet_after >= 0),
    order_id VARCHAR(64),
    trace_id VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ai_order_execution_reject_reason CHECK (
        reject_reason IS NULL OR reject_reason IN (
            'NOT_APPROVED',
            'CANDIDATE_NOT_FOUND',
            'CANDIDATE_OWNER_MISMATCH',
            'ALCOHOL_AGE_RESTRICTED',
            'ACTION_NOT_ALLOWED',
            'MANDATE_EXPIRED',
            'MERCHANT_NOT_ALLOWED',
            'CATEGORY_NOT_ALLOWED',
            'UNKNOWN_ITEM',
            'MAX_PER_CART_EXCEEDED',
            'PAYMENT_AMOUNT_MISMATCH',
            'BUDGET_EXCEEDED',
            'INSUFFICIENT_BALANCE',
            'DUPLICATE_EXECUTION',
            'CANDIDATE_MISMATCH',
            'ORDER_SERVICE_FAILED'
        )
    )
);

CREATE INDEX IF NOT EXISTS idx_ai_order_execution_user_created
    ON ai_order_execution (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_ai_order_execution_saga
    ON ai_order_execution (status, updated_at)
    WHERE status IN ('PENDING', 'ORDER_CREATED', 'COMPENSATION_REQUIRED');
