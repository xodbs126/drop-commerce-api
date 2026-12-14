-- dummy_buyer_ 구매자와 그 주문만 지움. 판매자 비밀번호(해시)는 그대로 둠 (drop-dummy-reset.sql이 판매자째 지움)
-- 드롭 더미까지 지우려면 이 파일 다음에 drop-dummy-reset.sql
-- docker exec -i drop-commerce-mariadb-1 sh -c 'mariadb -uroot -p"$MARIADB_ROOT_PASSWORD" drop_commerce' < dummy/order-dummy-reset.sql (Git Bash)

DROP PROCEDURE IF EXISTS delete_order_dummy;

DELIMITER //

CREATE PROCEDURE delete_order_dummy()
BEGIN
    DECLARE deleted INT DEFAULT 1;

    -- 559만 건을 한 트랜잭션으로 지우면 되돌리기 기록(undo)이 너무 커짐 → 10만 건씩
    WHILE deleted > 0 DO
        DELETE FROM purchase_order
        WHERE app_user_id IN (SELECT id FROM app_user WHERE username LIKE 'dummy\_buyer\_%')
        LIMIT 100000;
        SET deleted = ROW_COUNT();
    END WHILE;

    DELETE FROM app_user
    WHERE username LIKE 'dummy\_buyer\_%';
END //

DELIMITER ;

CALL delete_order_dummy();
DROP PROCEDURE delete_order_dummy;

SELECT (SELECT COUNT(*) FROM purchase_order)                                AS orders_left,
       (SELECT COUNT(*) FROM app_user WHERE username LIKE 'dummy\_buyer\_%') AS buyers_left;
