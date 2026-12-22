DELETE FROM commerce_example.products;
DELETE FROM commerce_example.points;

INSERT INTO commerce_example.products (id, price, quantity) VALUES (1, 100, 100);
INSERT INTO commerce_example.products (id, price, quantity) VALUES (2, 200, 100);

INSERT INTO commerce_example.points (amount, id, user_id) VALUES (10000, 1, 1);
