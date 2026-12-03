ALTER TABLE purchase_order
    ADD COLUMN product_name VARCHAR(150) NULL AFTER unit_price;

UPDATE purchase_order po
    JOIN product_drop pd ON pd.id = po.product_drop_id
    JOIN product p ON p.id = pd.product_id
SET po.product_name = p.name;

ALTER TABLE purchase_order
    MODIFY COLUMN product_name VARCHAR(150) NOT NULL;
