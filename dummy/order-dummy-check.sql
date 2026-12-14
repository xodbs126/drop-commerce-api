-- order-dummy.sql 결과 확인. 주문 559만 건 전체를 훑는 검사가 있어 몇 분 걸릴 수 있음
-- docker exec -i drop-commerce-mariadb-1 sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" drop_commerce -t' < dummy/order-dummy-check.sql (Git Bash)

SET NAMES utf8mb4;

-- 판매점 500개 전체로 넣었으면 orders = sold_quantity (12/14 집 PC 기준 5,591,438)
SELECT (SELECT COUNT(*) FROM app_user WHERE username LIKE 'dummy\_buyer\_%') AS buyers,
       (SELECT COUNT(*) FROM purchase_order)                                AS orders,
       (SELECT SUM(limited_quantity - remaining_quantity)
        FROM product_drop
        WHERE status = 'APPROVED')                                          AS sold_quantity,
       (SELECT COUNT(*) FROM app_user
        WHERE username LIKE 'dummy\_%' AND password NOT LIKE '$2a$%')       AS dummy_users_without_hash;

-- 전부 0
SELECT SUM(po.created_at < pd.start_at OR po.created_at >= pd.end_at)          AS ordered_outside_drop_time,
       SUM(pd.status <> 'APPROVED' OR pd.approved_at > po.created_at)          AS ordered_unapproved_drop,
       SUM(po.unit_price <> p.price)                                           AS unit_price_mismatch,
       SUM(po.product_name <> p.name)                                          AS product_name_mismatch,
       SUM(po.payment_expires_at <> po.created_at + INTERVAL 10 MINUTE)        AS payment_expires_mismatch,
       SUM(po.status <> 'COMPLETED')                                           AS not_completed,
       SUM(po.app_user_id = s.owner_app_user_id)                               AS bought_own_store_drop,
       SUM(po.created_at > NOW())                                              AS ordered_in_future
FROM purchase_order po
JOIN product_drop pd ON pd.id = po.product_drop_id
JOIN product p       ON p.id = pd.product_id
JOIN store s         ON s.id = p.store_id;

-- 전부 0: 드롭별 주문 수량 합 = 팔린 수량 / 한 사람이 한 드롭에서 1인 제한 넘게 삼
SELECT (SELECT COUNT(*)
        FROM (SELECT pd.id
              FROM product_drop pd
              JOIN purchase_order po ON po.product_drop_id = pd.id AND po.status <> 'CANCELLED'
              GROUP BY pd.id, pd.limited_quantity, pd.remaining_quantity
              HAVING SUM(po.quantity) <> pd.limited_quantity - pd.remaining_quantity) x) AS drop_sold_mismatch,
       (SELECT COUNT(*)
        FROM (SELECT po.product_drop_id
              FROM purchase_order po
              JOIN product_drop pd ON pd.id = po.product_drop_id
              WHERE po.status <> 'CANCELLED'
              GROUP BY po.product_drop_id, po.app_user_id, pd.max_quantity_per_user
              HAVING SUM(po.quantity) > pd.max_quantity_per_user) x)                    AS over_purchase_limit;

-- 참고 (0이 아니어도 됨): 바로 다음 id인데 주문 시각이 더 이른 쌍.
-- 시작 시각이 3분 안으로 붙은 드롭 두 개의 주문이 시간상 겹칠 때만 생김
SELECT COUNT(*) AS id_created_at_inversions
FROM purchase_order a
JOIN purchase_order b ON b.id = a.id + 1
WHERE b.created_at < a.created_at;

-- 분포: 판매점당 약 1.1만 건, 구매자당 약 56건 (명세서 가정 1.2만 · 60건)
SELECT 'store' AS per, MIN(cnt) AS min_orders, ROUND(AVG(cnt)) AS avg_orders, MAX(cnt) AS max_orders, COUNT(*) AS cnt
FROM (SELECT p.store_id, COUNT(*) AS cnt
      FROM purchase_order po
      JOIN product_drop pd ON pd.id = po.product_drop_id
      JOIN product p       ON p.id = pd.product_id
      GROUP BY p.store_id) x
UNION ALL
SELECT 'buyer', MIN(cnt), ROUND(AVG(cnt)), MAX(cnt), COUNT(*)
FROM (SELECT app_user_id, COUNT(*) AS cnt
      FROM purchase_order
      GROUP BY app_user_id) y;
