-- Test schema for REQ-006 delivery-app
-- Unit test 用 H2 in-memory database スキーマ

-- restaurants テーブル（配達先情報）
CREATE TABLE IF NOT EXISTS restaurants (
    restaurant_id       VARCHAR(64)  NOT NULL PRIMARY KEY,
    cognito_sub         VARCHAR(255) UNIQUE,
    restaurant_name     VARCHAR(255) NOT NULL,
    address             VARCHAR(512) NOT NULL,
    store_lat           DOUBLE       NOT NULL,
    store_lon           DOUBLE       NOT NULL,
    main_category       VARCHAR(64)  NOT NULL,
    store_category      VARCHAR(64)  NOT NULL,
    store_avg_prep_time INT          NOT NULL,
    is_chain_store      INT          NOT NULL DEFAULT 0,
    area_code           VARCHAR(16)  NOT NULL DEFAULT 'others',
    status              VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE',
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_restaurants_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_restaurants_prep_time CHECK (store_avg_prep_time >= 0),
    CONSTRAINT chk_restaurants_chain CHECK (is_chain_store IN (0, 1)),
    CONSTRAINT chk_restaurants_area CHECK (area_code IN ('shibuya', 'minato', 'shinjuku', 'chuo', 'others'))
);

-- users テーブル（テスト用の認証情報を保持）
CREATE TABLE IF NOT EXISTS users (
    user_id       VARCHAR(128)  NOT NULL PRIMARY KEY,
    cognito_sub   VARCHAR(255)  UNIQUE,
    role          VARCHAR(32)   NOT NULL,
    display_name  VARCHAR(255),
    store_id      VARCHAR(64),
    email         VARCHAR(255),
    is_active     BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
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

-- orders テーブル（配達対象の注文）
-- status: 注文状態（DELIVERY_SELECTION_IN_PROGRESS, DELIVERY_ASSIGNED, COOKING_COMPLETED, OUT_FOR_DELIVERY）
-- selection_request_id: 配達選定要求ID
-- selected_courier_user_id: 受諾した配達者ID
-- selection_completed_at: 受諾完了時刻
CREATE TABLE IF NOT EXISTS orders (
    order_id                 VARCHAR(64)  NOT NULL PRIMARY KEY,
    order_datetime           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    consumer_user_id         VARCHAR(128) NOT NULL,
    restaurant_id            VARCHAR(64)  NOT NULL,
    status                   VARCHAR(32)  NOT NULL DEFAULT 'STORE_PENDING',
    delivery_address         VARCHAR(512) NOT NULL,
    delivery_lat             DOUBLE       NOT NULL,
    delivery_lon             DOUBLE       NOT NULL,
    payment_method           VARCHAR(32)  NOT NULL,
    delivery_fee             NUMERIC(10,2) NOT NULL DEFAULT 0,
    item_count               INT          NOT NULL,
    total_price              NUMERIC(10,2) NOT NULL,
    menu_type_heavy          INT          NOT NULL DEFAULT 0,
    is_first_order           INT          NOT NULL DEFAULT 0,
    device_type              VARCHAR(16)  NOT NULL DEFAULT 'other',
    is_app_channel           INT          NOT NULL DEFAULT 0,
    estimated_delivery_minutes INT,
    delivery_time_min        NUMERIC(8,2),
    selection_request_id     VARCHAR(64),
    selected_courier_user_id VARCHAR(128),
    selection_completed_at   TIMESTAMP,
    delivery_started_at      TIMESTAMP,
    delivered_at             TIMESTAMP,
    created_at               TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (restaurant_id) REFERENCES restaurants(restaurant_id),
    CONSTRAINT chk_orders_status CHECK (status IN ('STORE_PENDING', 'STORE_ACCEPTED', 'DELIVERY_SELECTION_IN_PROGRESS', 'DELIVERY_ASSIGNED', 'COOKING_COMPLETED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'RECEIVED', 'SYSTEM_CANCELLED', 'USER_CANCELLED')),
    CONSTRAINT chk_orders_payment_method CHECK (payment_method IN ('credit_card', 'cash', 'points')),
    CONSTRAINT chk_orders_analysis_values CHECK (delivery_fee >= 0 AND item_count >= 1 AND total_price >= 0 AND menu_type_heavy IN (0, 1) AND is_first_order IN (0, 1) AND device_type IN ('pc', 'android', 'iphone', 'other') AND is_app_channel IN (0, 1))
);

-- delivery_candidates テーブル（配達候補者一覧）
-- selection_status: 候補状態（CANDIDATE, ACCEPTED）
-- candidate_distance_km: 配達距離（km、小数点以下3位）
-- rank: 候補順位（優先度）
CREATE TABLE IF NOT EXISTS delivery_candidates (
    order_id             VARCHAR(64)  NOT NULL,
    selection_request_id VARCHAR(64)  NOT NULL,
    courier_user_id      VARCHAR(128) NOT NULL,
    candidate_distance_km NUMERIC(8,3) NOT NULL,
    selection_status     VARCHAR(32)  NOT NULL DEFAULT 'CANDIDATE',
    rank                 INT          NOT NULL,
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_delivery_candidates PRIMARY KEY (selection_request_id, rank),
    CONSTRAINT fk_delivery_candidates_order FOREIGN KEY (order_id) REFERENCES orders(order_id),
    CONSTRAINT chk_delivery_candidates_rank CHECK (rank >= 1),
    CONSTRAINT chk_delivery_candidates_distance CHECK (candidate_distance_km >= 0),
    CONSTRAINT chk_delivery_candidates_status CHECK (selection_status IN ('CANDIDATE', 'ACCEPTED'))
);

-- delivery_candidates テーブルのインデックス
CREATE INDEX idx_delivery_candidates_courier
ON delivery_candidates(courier_user_id, selection_status);

CREATE INDEX idx_delivery_candidates_order
ON delivery_candidates(order_id);

CREATE INDEX idx_delivery_candidates_distance
ON delivery_candidates(order_id, candidate_distance_km);

CREATE INDEX idx_orders_consumer
ON orders(consumer_user_id);

CREATE INDEX idx_orders_restaurant_status
ON orders(restaurant_id, status);

CREATE INDEX idx_orders_courier_status
ON orders(selected_courier_user_id, status);

CREATE INDEX idx_orders_order_datetime
ON orders(order_datetime);

-- テスト用初期データ
INSERT INTO users (user_id, role, is_active) VALUES
    ('courier-user-001', 'courier', TRUE),
    ('courier-user-002', 'courier', TRUE),
    ('consumer-user-001', 'consumer', TRUE);

INSERT INTO restaurants (restaurant_id, restaurant_name, address, store_lat, store_lon, main_category, store_category, store_avg_prep_time, area_code) VALUES
    ('RST-00001', 'ラーメン太郎', '東京都渋谷区道玄坂1-2-3', 35.6595, 139.7015, 'yoshoku', 'ramen', 15, 'shibuya'),
    ('RST-00002', '中華料理花', '東京都渋谷区渋谷3-4-5', 35.6590, 139.7020, 'asia', 'chinese', 20, 'shibuya'),
    ('RST-00003', 'イタリア食堂', '東京都渋谷区表参道1-1-1', 35.6700, 139.7050, 'yoshoku', 'italian', 20, 'shibuya');

INSERT INTO orders (order_id, consumer_user_id, restaurant_id, status, delivery_address, delivery_lat, delivery_lon, payment_method, item_count, total_price, selection_request_id, created_at, updated_at) VALUES
    ('ORD-20260729-001', 'consumer-user-001', 'RST-00001', 'DELIVERY_SELECTION_IN_PROGRESS', '東京都渋谷区神宮前1-1-1', 35.6660, 139.7000, 'credit_card', 1, 0, 'REQ-20260729-001', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-002', 'consumer-user-001', 'RST-00002', 'DELIVERY_SELECTION_IN_PROGRESS', '東京都渋谷区南平台1-1-1', 35.6650, 139.7010, 'credit_card', 1, 0, 'REQ-20260729-002', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-003', 'consumer-user-001', 'RST-00003', 'DELIVERY_ASSIGNED', '東京都渋谷区神泉町1-1-1', 35.6620, 139.7030, 'credit_card', 1, 0, 'REQ-20260729-003', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-004', 'consumer-user-001', 'RST-00001', 'COOKING_COMPLETED', '東京都渋谷区富ヶ谷1-1-1', 35.6580, 139.7050, 'credit_card', 1, 0, 'REQ-20260729-004', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-005', 'consumer-user-001', 'RST-00002', 'OUT_FOR_DELIVERY', '東京都渋谷区初台1-1-1', 35.6700, 139.6980, 'credit_card', 1, 0, 'REQ-20260729-005', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO delivery_candidates (order_id, selection_request_id, courier_user_id, candidate_distance_km, selection_status, rank, created_at, updated_at) VALUES
    ('ORD-20260729-001', 'REQ-20260729-001', 'courier-user-001', 2.500, 'CANDIDATE', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-001', 'REQ-20260729-001', 'courier-user-002', 3.100, 'CANDIDATE', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-002', 'REQ-20260729-002', 'courier-user-001', 3.200, 'CANDIDATE', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-003', 'REQ-20260729-003', 'courier-user-001', 2.800, 'ACCEPTED', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-004', 'REQ-20260729-004', 'courier-user-001', 1.900, 'CANDIDATE', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ('ORD-20260729-005', 'REQ-20260729-005', 'courier-user-001', 4.500, 'ACCEPTED', 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
