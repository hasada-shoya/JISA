-- delivery-app ECS/RDS 事前作成用スキーマ (PostgreSQL)
-- application.yml の `spring.jpa.hibernate.ddl-auto=validate` で起動するため、
-- 起動前に本SQLを適用して不足テーブルを補完する。

CREATE TABLE IF NOT EXISTS delivery_candidates (
    order_id VARCHAR(64) NOT NULL,
    selection_request_id VARCHAR(64) NOT NULL,
    courier_user_id VARCHAR(128) NOT NULL,
    rank INTEGER NOT NULL,
    selection_status VARCHAR(32) NOT NULL DEFAULT 'CANDIDATE',
    candidate_distance_km NUMERIC(8, 3) NOT NULL,
    estimated_pickup_travel_seconds INTEGER NOT NULL DEFAULT 0,
    estimated_delivery_travel_seconds INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_delivery_candidates PRIMARY KEY (selection_request_id, rank),
    CONSTRAINT fk_delivery_candidates_order
        FOREIGN KEY (order_id)
        REFERENCES orders (order_id),
    CONSTRAINT chk_delivery_candidates_rank CHECK (rank >= 1),
    CONSTRAINT chk_delivery_candidates_distance CHECK (candidate_distance_km >= 0),
    CONSTRAINT chk_delivery_candidates_pickup_seconds CHECK (estimated_pickup_travel_seconds >= 0),
    CONSTRAINT chk_delivery_candidates_delivery_seconds CHECK (estimated_delivery_travel_seconds >= 0),
    CONSTRAINT chk_delivery_candidates_status CHECK (selection_status IN ('CANDIDATE', 'ACCEPTED'))
);

ALTER TABLE delivery_candidates
    ADD COLUMN IF NOT EXISTS estimated_pickup_travel_seconds INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS estimated_delivery_travel_seconds INTEGER NOT NULL DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_delivery_candidates_courier
    ON delivery_candidates (courier_user_id, selection_status);

CREATE INDEX IF NOT EXISTS idx_delivery_candidates_order
    ON delivery_candidates (order_id);

CREATE INDEX IF NOT EXISTS idx_delivery_candidates_distance
    ON delivery_candidates (order_id, candidate_distance_km);
