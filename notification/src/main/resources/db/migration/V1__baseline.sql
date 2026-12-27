-- Baseline of the schema as Hibernate created it before Flyway existed.
create table if not exists notifications (
    id             uuid not null primary key,
    customer_id    bigint not null,
    customer_email varchar(255) not null,
    title          varchar(255) not null,
    message        varchar(255) not null,
    type           varchar(255) not null,
    is_read        boolean not null,
    created_at     timestamp(6) not null,
    updated_at     timestamp(6)
);
