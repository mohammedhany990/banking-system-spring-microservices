-- Baseline of the schema as Hibernate created it before Flyway existed.
create sequence if not exists customer_id_seq start with 1 increment by 1;

create table if not exists customers (
    id          bigint not null primary key,
    first_name  varchar(255),
    last_name   varchar(255),
    username    varchar(255),
    email       varchar(255) not null unique,
    phone       varchar(255),
    address     varchar(255),
    active      boolean not null
);
