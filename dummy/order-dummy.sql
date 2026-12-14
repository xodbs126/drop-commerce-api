-- F-45 측정용 주문 더미: 구매자 10만 명, 주문 약 559만 건 (드롭 더미에서 팔린 수량만큼)
-- docker exec -i drop-commerce-mariadb-1 sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" drop_commerce' < dummy/order-dummy.sql (Git Bash)
-- drop-dummy.sql을 넣은 DB에서, 주문 0건 · 회원 id 501 이상이 비어 있을 때만 실행할 것 (아니면 아무것도 넣지 않고 멈춤)
-- 중간에 실패하면 이미 끝난 묶음은 남아 있음 → order-dummy-reset.sql로 지운 뒤 다시 실행
--
-- 소량 확인 (판매점 1~5의 드롭에만 주문, 구매자 1,000명):
-- { echo 'SET @order_store_count = 5, @buyer_count = 1000;'; cat dummy/order-dummy.sql; } | docker exec -i drop-commerce-mariadb-1 sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" drop_commerce'
--
-- 규칙 (명세서 4장 가정 + 12/14 결정):
-- 1) 주문은 '승인됐고 팔린 수량이 있는 드롭'에만, 주문당 1개, 팔린 수량(한정수량 - 남은 수량)만큼 만든다
--    → 드롭 행은 바꾸지 않는다 (F-35 측정 데이터 그대로)
-- 2) 상태는 모두 COMPLETED. PAYMENT_PENDING은 결제 기한이 이미 지난 주문이 되어, 감시 기능을 켜면 한꺼번에 취소됨
-- 3) 주문 시각 = 드롭 시작 + n초 (n = 그 드롭 안의 순번). 결제 기한 = 주문 시각 + 10분
-- 4) 주문 id는 드롭 시작 시각 순으로 커진다 (IDENTITY처럼 늦게 만든 주문일수록 큼)
-- 5) 구매자 = 501 + MOD(주문 id - 1, 구매자 수). 한 드롭의 주문은 id가 연속이라 구매자가 겹치지 않음 → 1인 제한(1~5) 지킴
-- 6) 판매자 · 구매자 비밀번호 = dummy-password (k6 로그인용)

SET NAMES utf8mb4;

-- 앞에서 SET 하면 그 값을 씀
SET @order_store_count = COALESCE(@order_store_count, 500);
SET @buyer_count       = COALESCE(@buyer_count, 100000);
-- 한 번에 넣을 드롭 수. 드롭 1,000개 ≈ 주문 10만 건, 한 묶음 = 한 트랜잭션
SET @drops_per_batch   = COALESCE(@drops_per_batch, 1000);

SET @buyer_id_from = 501;
-- 'dummy-password'를 BCryptPasswordEncoder(spring-security-crypto 7.1.1, strength 10)로 만든 값
SET @dummy_password_hash = '$2a$10$GmX5nBWBEvYkgn9OOCEOOeE4c0moBxcTI4llajwM0vG6ckqRkldf2';

DROP PROCEDURE IF EXISTS insert_order_dummy;

DELIMITER //

CREATE PROCEDURE insert_order_dummy()
BEGIN
    DECLARE batch_from INT DEFAULT 1;
    DECLARE drop_total INT;

    -- 1. 넣어도 되는 DB인지 확인
    IF (SELECT COUNT(*) FROM purchase_order) > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'purchase_order is not empty';
    END IF;
    IF (SELECT COUNT(*) FROM app_user WHERE id >= @buyer_id_from) > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'app_user id >= 501 already exists';
    END IF;
    IF (SELECT COUNT(*) FROM app_user WHERE username LIKE 'dummy\_owner\_%') < @order_store_count THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'run drop-dummy.sql first';
    END IF;
    -- 한 드롭의 최대 팔린 수량(190)보다 구매자가 적으면 같은 드롭에서 구매자가 겹침
    IF @buyer_count < 200 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'buyer_count must be >= 200';
    END IF;

    -- 2. 주문을 만들 드롭: 시작 시각 순 번호(rn)와 그 앞 드롭들의 팔린 수량 합(id_offset)
    --    (임시 테이블이라 여기서 실패해도 DB에 남는 것 없음)
    DROP TEMPORARY TABLE IF EXISTS order_dummy_drop;
    CREATE TEMPORARY TABLE order_dummy_drop (
        rn        INT          NOT NULL PRIMARY KEY,
        drop_id   BIGINT       NOT NULL,
        sold      INT          NOT NULL,
        start_at  DATETIME     NOT NULL,
        price     INT          NOT NULL,
        name      VARCHAR(150) NOT NULL,
        id_offset BIGINT       NOT NULL
    );

    INSERT INTO order_dummy_drop (rn, drop_id, sold, start_at, price, name, id_offset)
    SELECT ROW_NUMBER() OVER w,
           pd.id,
           pd.limited_quantity - pd.remaining_quantity,
           pd.start_at,
           p.price,
           p.name,
           -- 첫 드롭은 앞 드롭이 없어 SUM이 NULL → 0
           COALESCE(SUM(pd.limited_quantity - pd.remaining_quantity)
                        OVER (w ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING), 0)
    FROM product_drop pd
    JOIN product p  ON p.id = pd.product_id
    JOIN store s    ON s.id = p.store_id
    JOIN app_user u ON u.id = s.owner_app_user_id
    WHERE u.username LIKE 'dummy\_owner\_%'
      AND s.id <= @order_store_count
      AND pd.status = 'APPROVED'
      AND pd.limited_quantity > pd.remaining_quantity
    WINDOW w AS (ORDER BY pd.start_at, pd.id);

    SELECT COUNT(*), SUM(sold) INTO drop_total, @order_total FROM order_dummy_drop;
    SELECT drop_total AS drops_with_orders, @order_total AS orders_to_insert;

    -- 3. 구매자 + 판매자 비밀번호
    INSERT INTO app_user (id, username, password)
    SELECT @buyer_id_from - 1 + seq,
           CONCAT('dummy_buyer_', LPAD(seq, 6, '0')),
           @dummy_password_hash
    FROM seq_1_to_100000
    WHERE seq <= @buyer_count;

    UPDATE app_user
    SET password = @dummy_password_hash
    WHERE username LIKE 'dummy\_owner\_%';

    -- 4. 주문: 드롭 묶음마다 한 트랜잭션 (id 순서대로 넣어 PK 끝에만 붙게)
    WHILE batch_from <= drop_total DO
        INSERT INTO purchase_order (id, app_user_id, product_drop_id, quantity, unit_price, product_name,
                                    status, payment_expires_at, created_at)
        SELECT d.id_offset + s.seq,
               @buyer_id_from + MOD(d.id_offset + s.seq - 1, @buyer_count),
               d.drop_id,
               1,
               d.price,
               d.name,
               'COMPLETED',
               d.start_at + INTERVAL s.seq SECOND + INTERVAL 10 MINUTE,
               d.start_at + INTERVAL s.seq SECOND
        FROM order_dummy_drop d
        JOIN seq_1_to_200 s ON s.seq <= d.sold
        WHERE d.rn BETWEEN batch_from AND batch_from + @drops_per_batch - 1
        ORDER BY d.id_offset + s.seq;

        SELECT CONCAT('inserted drops ', LEAST(batch_from + @drops_per_batch - 1, drop_total), ' / ', drop_total) AS progress;
        SET batch_from = batch_from + @drops_per_batch;
    END WHILE;

    DROP TEMPORARY TABLE order_dummy_drop;
END //

DELIMITER ;

CALL insert_order_dummy();
DROP PROCEDURE insert_order_dummy;

-- 통계를 새로 계산해 측정 때 옵티마이저가 옛 행 수(0건)로 계획을 세우지 않게
ANALYZE TABLE app_user, purchase_order;
