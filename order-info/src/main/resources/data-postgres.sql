-- テストデータ投入用 SQL (PostgreSQL)
-- カスタマー: d7e45a78-8051-70c3-81a8-cabc07f830f7 (Cognito ユーザ)
-- 適用前提: schema-postgres.sql が適用済みであること（schema自動適用とは分離し、本ファイルは手動/明示投入のみとする）。
\set ON_ERROR_STOP on

BEGIN;

DO $$
BEGIN
    IF to_regclass('public.restaurants') IS NULL
       OR to_regclass('public.products') IS NULL
       OR to_regclass('public.orders') IS NULL
       OR to_regclass('public.order_items') IS NULL
       OR to_regclass('public.consumer_delivery_profiles') IS NULL THEN
        RAISE EXCEPTION 'schema-postgres.sql が未適用です。先にスキーマを適用してください';
    END IF;
END
$$;

-- ----------------------------------------------------------------
-- 1. レストラン（注文の外部キー参照のため必要）
-- ----------------------------------------------------------------
INSERT INTO restaurants (restaurant_id, restaurant_name, address, store_lat, store_lon,
    main_category, store_category, store_avg_prep_time, is_chain_store, area_code, status,
    created_at, updated_at)
VALUES
    ('47c42ac8-2081-707f-1b5e-c20a7336fe0a', '東京焼肉 銀座店',       '東京都中央区銀座1-1-1',       35.66616240759129, 139.70533615026042,
    'washoku', 'yakiniku', 8, 1, 'shibuya', 'ACTIVE', '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('27f4ea18-f041-70d2-c4be-75a44e3ec158', 'バーガーハウス 新宿店', '東京都新宿区西新宿2-1-1',     35.65195668321302, 139.69966463500467,
    'yoshoku', 'gourmet_burger', 12, 0, 'shibuya', 'ACTIVE', '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('9704caa8-8051-70ba-d9bf-bd22ecd0672e', '寿司処 渋谷店',         '東京都渋谷区宇田川町1-2-3',   35.65524554503989, 139.75179245214167,
    'washoku', 'sushi', 11, 1, 'minato', 'ACTIVE', '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('27642a38-b021-7040-be9a-6a55891d4e2b', 'ピッツァ・ロッサ',       '東京都港区南青山3-4-5',       35.68863394147824, 139.76939109046057,
    'yoshoku', 'pizza', 8, 0, 'others', 'ACTIVE', '2026-07-01 10:00:00', '2026-07-01 10:00:00')
ON CONFLICT (restaurant_id) DO UPDATE
SET store_lat = EXCLUDED.store_lat,
    store_lon = EXCLUDED.store_lon,
    main_category = EXCLUDED.main_category,
    store_category = EXCLUDED.store_category,
    store_avg_prep_time = EXCLUDED.store_avg_prep_time,
    is_chain_store = EXCLUDED.is_chain_store,
    area_code = EXCLUDED.area_code,
    status = EXCLUDED.status,
    updated_at = CURRENT_TIMESTAMP;

-- ----------------------------------------------------------------
-- 2. 商品（注文明細の外部キー参照のため必要）
-- ----------------------------------------------------------------
INSERT INTO products (product_id, restaurant_id, product_name, unit_price, category, stock_quantity,
    available_flag, created_at, updated_at)
VALUES
    ('prod-001', '47c42ac8-2081-707f-1b5e-c20a7336fe0a', '牛カルビ定食',       1800.00, 'main',   50,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-002', '47c42ac8-2081-707f-1b5e-c20a7336fe0a', '豚ロース定食',       1500.00, 'main',   50,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-003', '47c42ac8-2081-707f-1b5e-c20a7336fe0a', 'ビビンバ',           1200.00, 'main',   30,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-004', '47c42ac8-2081-707f-1b5e-c20a7336fe0a', 'キムチ盛り合わせ',    600.00, 'side',   80,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-005', '47c42ac8-2081-707f-1b5e-c20a7336fe0a', 'コーン茶',            300.00, 'drink', 200, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-011', '27f4ea18-f041-70d2-c4be-75a44e3ec158', 'チーズバーガー',       800.00, 'burger', 100, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-012', '27f4ea18-f041-70d2-c4be-75a44e3ec158', 'フライドポテト（M）', 400.00, 'side',   100, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-013', '27f4ea18-f041-70d2-c4be-75a44e3ec158', 'ダブルバーガーセット', 1200.00, 'burger', 80, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-014', '27f4ea18-f041-70d2-c4be-75a44e3ec158', 'コーラ（M）',          250.00, 'drink', 200, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-021', '9704caa8-8051-70ba-d9bf-bd22ecd0672e', '特上にぎり 10貫',    3500.00, 'sushi',  20,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-022', '9704caa8-8051-70ba-d9bf-bd22ecd0672e', 'サーモン軍艦 2個',    600.00, 'sushi',  40,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-023', '9704caa8-8051-70ba-d9bf-bd22ecd0672e', '味噌汁',              200.00, 'soup',  100, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-031', '27642a38-b021-7040-be9a-6a55891d4e2b', 'マルゲリータ（M）',  1400.00, 'pizza',  30,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-032', '27642a38-b021-7040-be9a-6a55891d4e2b', 'クアトロフォルマッジ', 1600.00, 'pizza', 30, true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-033', '27642a38-b021-7040-be9a-6a55891d4e2b', 'シーザーサラダ',       900.00, 'salad',  40,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00'),
    ('prod-034', '27642a38-b021-7040-be9a-6a55891d4e2b', 'ティラミス',           700.00, 'sweets', 25,  true,  '2026-07-01 10:00:00', '2026-07-01 10:00:00')
ON CONFLICT (product_id) DO NOTHING;

UPDATE products product
SET estimated_cooking_minutes = restaurant.store_avg_prep_time,
    updated_at = CURRENT_TIMESTAMP
FROM restaurants restaurant
WHERE product.restaurant_id = restaurant.restaurant_id;

-- ----------------------------------------------------------------
-- 3. カスタマー配達プロフィール
-- ----------------------------------------------------------------
INSERT INTO consumer_delivery_profiles (consumer_user_id, default_delivery_address, customer_lat, customer_lon,
    created_at, updated_at)
VALUES
    ('d7e45a78-8051-70c3-81a8-cabc07f830f7',
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501',
     35.6580, 139.7016,
     '2026-07-31 13:33:00', '2026-07-31 13:33:00')
ON CONFLICT (consumer_user_id) DO NOTHING;

-- ----------------------------------------------------------------
-- 4. 注文（全ステータス + 過去の注文履歴）
-- ----------------------------------------------------------------
ALTER TABLE orders
    ALTER COLUMN item_count SET DEFAULT 1;

INSERT INTO orders (order_id, consumer_user_id, restaurant_id, status, payment_method,
    total_price, delivery_address, delivery_lat, delivery_lon,
    selected_courier_user_id, selection_request_id,
    created_at, accepted_at, selection_started_at, selection_completed_at,
    cooking_completed_at, delivery_started_at, delivered_at, received_at, cancelled_at,
    estimated_delivery_minutes, updated_at)
VALUES
    -- ステータス: STORE_PENDING（注文直後・当日）
    ('order-001', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'STORE_PENDING', 'credit_card', 3300.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     NULL, NULL,
     '2026-08-04 10:00:00', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
     NULL, '2026-08-04 10:00:00'),

    -- ステータス: STORE_ACCEPTED（当日）
    ('order-002', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'STORE_ACCEPTED', 'credit_card', 2400.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     NULL, NULL,
     '2026-08-04 10:05:00', '2026-08-04 10:07:00', NULL, NULL, NULL, NULL, NULL, NULL, NULL,
     NULL, '2026-08-04 10:07:00'),

    -- ステータス: DELIVERY_SELECTION_IN_PROGRESS（当日）
    ('order-003', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '9704caa8-8051-70ba-d9bf-bd22ecd0672e',
     'DELIVERY_SELECTION_IN_PROGRESS', 'credit_card', 4500.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     NULL, 'sel-req-003',
     '2026-08-04 09:50:00', '2026-08-04 09:52:00', '2026-08-04 09:53:00', NULL, NULL, NULL, NULL, NULL, NULL,
     NULL, '2026-08-04 09:53:00'),

    -- ステータス: DELIVERY_ASSIGNED（当日）
    ('order-004', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '27f4ea18-f041-70d2-c4be-75a44e3ec158',
     'DELIVERY_ASSIGNED', 'cash', 1650.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-001', 'sel-req-004',
     '2026-08-04 09:30:00', '2026-08-04 09:32:00', '2026-08-04 09:33:00', '2026-08-04 09:36:00',
     NULL, NULL, NULL, NULL, NULL,
     35, '2026-08-04 09:36:00'),

    -- ステータス: COOKING_COMPLETED（当日）
    ('order-005', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '27642a38-b021-7040-be9a-6a55891d4e2b',
     'COOKING_COMPLETED', 'credit_card', 3900.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-002', 'sel-req-005',
     '2026-08-04 09:00:00', '2026-08-04 09:02:00', '2026-08-04 09:03:00', '2026-08-04 09:06:00',
     '2026-08-04 09:20:00', NULL, NULL, NULL, NULL,
     30, '2026-08-04 09:20:00'),

    -- ステータス: OUT_FOR_DELIVERY（当日夕方）
    ('order-006', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'OUT_FOR_DELIVERY', 'credit_card', 3600.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-001', 'sel-req-006',
     '2026-08-03 18:00:00', '2026-08-03 18:02:00', '2026-08-03 18:03:00', '2026-08-03 18:06:00',
     '2026-08-03 18:25:00', '2026-08-03 18:28:00', NULL, NULL, NULL,
     40, '2026-08-03 18:28:00'),

    -- ステータス: DELIVERED（昨日昼）
    ('order-007', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'DELIVERED', 'credit_card', 1800.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-002', 'sel-req-007',
     '2026-08-03 12:00:00', '2026-08-03 12:02:00', '2026-08-03 12:03:00', '2026-08-03 12:06:00',
     '2026-08-03 12:20:00', '2026-08-03 12:23:00', '2026-08-03 12:45:00', NULL, NULL,
     35, '2026-08-03 12:45:00'),

    -- ステータス: RECEIVED（昨日夜）
    ('order-008', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '9704caa8-8051-70ba-d9bf-bd22ecd0672e',
     'RECEIVED', 'credit_card', 8600.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-003', 'sel-req-008',
     '2026-08-03 19:00:00', '2026-08-03 19:03:00', '2026-08-03 19:04:00', '2026-08-03 19:08:00',
     '2026-08-03 19:30:00', '2026-08-03 19:33:00', '2026-08-03 19:55:00', '2026-08-03 19:58:00', NULL,
     45, '2026-08-03 19:58:00'),

    -- ステータス: SYSTEM_CANCELLED（2日前）
    ('order-009', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '27f4ea18-f041-70d2-c4be-75a44e3ec158',
     'SYSTEM_CANCELLED', 'credit_card', 1200.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     NULL, NULL,
     '2026-08-02 15:00:00', NULL, NULL, NULL, NULL, NULL, NULL, NULL, '2026-08-02 15:10:00',
     NULL, '2026-08-02 15:10:00'),

    -- 過去注文 ①: RECEIVED（7/30 昼）
    ('order-010', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '27642a38-b021-7040-be9a-6a55891d4e2b',
     'RECEIVED', 'credit_card', 4600.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-001', 'sel-req-010',
     '2026-07-30 12:10:00', '2026-07-30 12:13:00', '2026-07-30 12:14:00', '2026-07-30 12:18:00',
     '2026-07-30 12:35:00', '2026-07-30 12:38:00', '2026-07-30 13:00:00', '2026-07-30 13:02:00', NULL,
     38, '2026-07-30 13:02:00'),

    -- 過去注文 ②: RECEIVED（7/25 夜）
    ('order-011', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'RECEIVED', 'cash', 5700.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-002', 'sel-req-011',
     '2026-07-25 20:00:00', '2026-07-25 20:03:00', '2026-07-25 20:04:00', '2026-07-25 20:09:00',
     '2026-07-25 20:25:00', '2026-07-25 20:28:00', '2026-07-25 20:52:00', '2026-07-25 20:55:00', NULL,
     42, '2026-07-25 20:55:00'),

    -- 過去注文 ③: RECEIVED（7/20 昼）
    ('order-012', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '27f4ea18-f041-70d2-c4be-75a44e3ec158',
     'RECEIVED', 'credit_card', 2100.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-003', 'sel-req-012',
     '2026-07-20 12:30:00', '2026-07-20 12:32:00', '2026-07-20 12:33:00', '2026-07-20 12:36:00',
     '2026-07-20 12:48:00', '2026-07-20 12:50:00', '2026-07-20 13:10:00', '2026-07-20 13:12:00', NULL,
     30, '2026-07-20 13:12:00'),

    -- 過去注文 ④: SYSTEM_CANCELLED（7/15）
    ('order-013', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '9704caa8-8051-70ba-d9bf-bd22ecd0672e',
     'SYSTEM_CANCELLED', 'credit_card', 4300.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     NULL, NULL,
     '2026-07-15 19:00:00', '2026-07-15 19:03:00', NULL, NULL, NULL, NULL, NULL, NULL, '2026-07-15 19:25:00',
     NULL, '2026-07-15 19:25:00'),

    -- 過去注文 ⑤: RECEIVED（7/10 夜・大口注文）
    ('order-014', 'd7e45a78-8051-70c3-81a8-cabc07f830f7', '47c42ac8-2081-707f-1b5e-c20a7336fe0a',
     'RECEIVED', 'credit_card', 9300.00,
     '東京都渋谷区道玄坂1-2-3 渋谷ビル 501', 35.6580, 139.7016,
     'courier-user-001', 'sel-req-014',
     '2026-07-10 19:30:00', '2026-07-10 19:33:00', '2026-07-10 19:34:00', '2026-07-10 19:40:00',
     '2026-07-10 20:00:00', '2026-07-10 20:05:00', '2026-07-10 20:35:00', '2026-07-10 20:38:00', NULL,
     55, '2026-07-10 20:38:00')
ON CONFLICT (order_id) DO NOTHING;

-- ----------------------------------------------------------------
-- 5. 注文明細
-- ----------------------------------------------------------------
INSERT INTO order_items (order_id, line_no, product_id, product_name_snapshot, unit_price_snapshot, quantity, created_at)
SELECT order_id,
    row_number() OVER (PARTITION BY order_id ORDER BY order_item_id)::integer,
       product_id,
       product_name,
       unit_price,
       quantity,
    created_at::timestamp
FROM (VALUES
    -- order-001 (STORE_PENDING): 牛カルビ + 豚ロース
    ('item-001-1', 'order-001', 'prod-001', '牛カルビ定食',       1800.00, 1, '2026-08-04 10:00:00'),
    ('item-001-2', 'order-001', 'prod-002', '豚ロース定食',       1500.00, 1, '2026-08-04 10:00:00'),

    -- order-002 (STORE_ACCEPTED): 牛カルビ + キムチ + コーン茶
    ('item-002-1', 'order-002', 'prod-001', '牛カルビ定食',       1800.00, 1, '2026-08-04 10:05:00'),
    ('item-002-2', 'order-002', 'prod-004', 'キムチ盛り合わせ',    600.00, 1, '2026-08-04 10:05:00'),

    -- order-003 (DELIVERY_SELECTION_IN_PROGRESS): 特上にぎり + サーモン軍艦 + 味噌汁
    ('item-003-1', 'order-003', 'prod-021', '特上にぎり 10貫',   3500.00, 1, '2026-08-04 09:50:00'),
    ('item-003-2', 'order-003', 'prod-022', 'サーモン軍艦 2個',   600.00, 1, '2026-08-04 09:50:00'),
    ('item-003-3', 'order-003', 'prod-023', '味噌汁',             200.00, 2, '2026-08-04 09:50:00'),

    -- order-004 (DELIVERY_ASSIGNED): ダブルバーガーセット + コーラ
    ('item-004-1', 'order-004', 'prod-013', 'ダブルバーガーセット', 1200.00, 1, '2026-08-04 09:30:00'),
    ('item-004-2', 'order-004', 'prod-014', 'コーラ（M）',          250.00, 1, '2026-08-04 09:30:00'),
    ('item-004-3', 'order-004', 'prod-012', 'フライドポテト（M）',  400.00, 1, '2026-08-04 09:30:00'),

    -- order-005 (COOKING_COMPLETED): マルゲリータ + クアトロ + サラダ + ティラミス
    ('item-005-1', 'order-005', 'prod-031', 'マルゲリータ（M）',   1400.00, 1, '2026-08-04 09:00:00'),
    ('item-005-2', 'order-005', 'prod-032', 'クアトロフォルマッジ', 1600.00, 1, '2026-08-04 09:00:00'),
    ('item-005-3', 'order-005', 'prod-033', 'シーザーサラダ',        900.00, 1, '2026-08-04 09:00:00'),

    -- order-006 (OUT_FOR_DELIVERY): 牛カルビ×2 + キムチ
    ('item-006-1', 'order-006', 'prod-001', '牛カルビ定食',       1800.00, 2, '2026-08-03 18:00:00'),
    ('item-006-2', 'order-006', 'prod-004', 'キムチ盛り合わせ',    600.00, 2, '2026-08-03 18:00:00'),

    -- order-007 (DELIVERED): 牛カルビ定食
    ('item-007-1', 'order-007', 'prod-001', '牛カルビ定食',       1800.00, 1, '2026-08-03 12:00:00'),

    -- order-008 (RECEIVED): 特上にぎり×2 + サーモン軍艦 + 味噌汁×2
    ('item-008-1', 'order-008', 'prod-021', '特上にぎり 10貫',   3500.00, 2, '2026-08-03 19:00:00'),
    ('item-008-2', 'order-008', 'prod-022', 'サーモン軍艦 2個',   600.00, 2, '2026-08-03 19:00:00'),
    ('item-008-3', 'order-008', 'prod-023', '味噌汁',             200.00, 2, '2026-08-03 19:00:00'),

    -- order-009 (SYSTEM_CANCELLED): ダブルバーガーセット + コーラ
    ('item-009-1', 'order-009', 'prod-013', 'ダブルバーガーセット', 1200.00, 1, '2026-08-02 15:00:00'),

    -- order-010 (RECEIVED): マルゲリータ + クアトロ + ティラミス
    ('item-010-1', 'order-010', 'prod-031', 'マルゲリータ（M）',   1400.00, 1, '2026-07-30 12:10:00'),
    ('item-010-2', 'order-010', 'prod-032', 'クアトロフォルマッジ', 1600.00, 1, '2026-07-30 12:10:00'),
    ('item-010-3', 'order-010', 'prod-033', 'シーザーサラダ',        900.00, 1, '2026-07-30 12:10:00'),
    ('item-010-4', 'order-010', 'prod-034', 'ティラミス',            700.00, 1, '2026-07-30 12:10:00'),

    -- order-011 (RECEIVED): 牛カルビ + ビビンバ + キムチ×2 + コーン茶×2
    ('item-011-1', 'order-011', 'prod-001', '牛カルビ定食',       1800.00, 1, '2026-07-25 20:00:00'),
    ('item-011-2', 'order-011', 'prod-002', '豚ロース定食',       1500.00, 1, '2026-07-25 20:00:00'),
    ('item-011-3', 'order-011', 'prod-003', 'ビビンバ',           1200.00, 1, '2026-07-25 20:00:00'),
    ('item-011-4', 'order-011', 'prod-004', 'キムチ盛り合わせ',    600.00, 2, '2026-07-25 20:00:00'),
    ('item-011-5', 'order-011', 'prod-005', 'コーン茶',            300.00, 2, '2026-07-25 20:00:00'),

    -- order-012 (RECEIVED): ダブルバーガーセット + ポテト + コーラ
    ('item-012-1', 'order-012', 'prod-013', 'ダブルバーガーセット', 1200.00, 1, '2026-07-20 12:30:00'),
    ('item-012-2', 'order-012', 'prod-012', 'フライドポテト（M）',  400.00, 1, '2026-07-20 12:30:00'),
    ('item-012-3', 'order-012', 'prod-014', 'コーラ（M）',          250.00, 2, '2026-07-20 12:30:00'),

    -- order-013 (SYSTEM_CANCELLED): 特上にぎり + サーモン軍艦
    ('item-013-1', 'order-013', 'prod-021', '特上にぎり 10貫',   3500.00, 1, '2026-07-15 19:00:00'),
    ('item-013-2', 'order-013', 'prod-022', 'サーモン軍艦 2個',   600.00, 1, '2026-07-15 19:00:00'),

    -- order-014 (RECEIVED): 牛カルビ×3 + 豚ロース×2 + キムチ×2 + コーン茶×3
    ('item-014-1', 'order-014', 'prod-001', '牛カルビ定食',       1800.00, 3, '2026-07-10 19:30:00'),
    ('item-014-2', 'order-014', 'prod-002', '豚ロース定食',       1500.00, 2, '2026-07-10 19:30:00'),
    ('item-014-3', 'order-014', 'prod-004', 'キムチ盛り合わせ',    600.00, 2, '2026-07-10 19:30:00'),
    ('item-014-4', 'order-014', 'prod-005', 'コーン茶',            300.00, 3, '2026-07-10 19:30:00')
) AS seed(order_item_id, order_id, product_id, product_name, unit_price, quantity, created_at)
ON CONFLICT (order_id, line_no) DO NOTHING;

UPDATE orders
SET order_datetime = created_at,
    delivery_time_min = CASE
        WHEN delivered_at IS NOT NULL
        THEN ROUND((EXTRACT(EPOCH FROM (delivered_at - created_at)) / 60.0)::NUMERIC, 2)
        ELSE NULL
    END;

UPDATE orders order_record
SET item_count = item_totals.item_count
FROM (
    SELECT order_id, SUM(quantity)::INTEGER AS item_count
    FROM order_items
    GROUP BY order_id
) item_totals
WHERE item_totals.order_id = order_record.order_id;

UPDATE orders SET is_first_order = 0;

WITH ranked_orders AS (
    SELECT order_id,
           ROW_NUMBER() OVER (
               PARTITION BY consumer_user_id
               ORDER BY order_datetime, order_id
           ) AS order_number
    FROM orders
)
UPDATE orders order_record
SET is_first_order = 1
FROM ranked_orders
WHERE ranked_orders.order_id = order_record.order_id
  AND ranked_orders.order_number = 1;

ALTER TABLE orders
    ALTER COLUMN item_count DROP DEFAULT;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM orders WHERE payment_method NOT IN ('credit_card', 'cash', 'points')
    ) THEN
        RAISE EXCEPTION 'orders contains a payment_method outside credit_card/cash/points';
    END IF;

    IF EXISTS (
        SELECT 1 FROM order_items item
        LEFT JOIN orders order_record ON order_record.order_id = item.order_id
        LEFT JOIN products product ON product.product_id = item.product_id
        WHERE order_record.order_id IS NULL OR product.product_id IS NULL
    ) THEN
        RAISE EXCEPTION 'order_items contains an orphan order_id or product_id reference';
    END IF;

    IF EXISTS (
        SELECT 1 FROM orders WHERE restaurant_id NOT IN (SELECT restaurant_id FROM restaurants)
    ) THEN
        RAISE EXCEPTION 'orders contains an orphan restaurant_id reference';
    END IF;
END
$$;

COMMIT;
