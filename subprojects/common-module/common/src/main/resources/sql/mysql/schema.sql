CREATE DATABASE IF NOT EXISTS commerce_example;
CREATE DATABASE IF NOT EXISTS order_example;
CREATE DATABASE IF NOT EXISTS product_example;
CREATE DATABASE IF NOT EXISTS point_example;

CREATE TABLE IF NOT EXISTS commerce_example.order_items
(
    id         bigint auto_increment
        primary key,
    order_id   bigint null,
    product_id bigint null,
    quantity   bigint null
);

CREATE TABLE IF NOT EXISTS commerce_example.orders
(
    id     bigint auto_increment
        primary key,
    status enum ('COMPLETED', 'CREATED') null
);

CREATE TABLE IF NOT EXISTS commerce_example.points
(
    amount  bigint null,
    id      bigint auto_increment
        primary key,
    user_id bigint null,
    version bigint not null default 0
);

CREATE TABLE IF NOT EXISTS commerce_example.products
(
    id       bigint auto_increment
        primary key,
    price    bigint null,
    quantity bigint null,
    version  bigint not null default 0
);

