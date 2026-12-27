-- A request key is what makes a retry safe: the second call with the same key is answered with
-- the first one's result instead of moving the money twice. The key therefore belongs to one
-- customer, not to the bank. Two customers that happen to pick the same key are two different
-- payments, and the second one must get its own row rather than being shown the first one's.
--
-- Transactions gain the customer that owns the money, so a key can be looked up with it. Rows
-- written before this column existed keep a null customer: nothing in this database can tell
-- which customer those accounts belong to (the accounts live in another service's database),
-- and guessing would attach somebody else's money to a customer. They are left as they are, and
-- the service fills the column for every row it writes from here on.
alter table transactions add column if not exists customer_id bigint;

do $$
declare existing record;
begin
    for existing in
        select conname from pg_constraint
         where conrelid = 'transactions'::regclass
           and contype = 'u'
           and conkey = (select array_agg(a.attnum) from pg_attribute a
                          where a.attrelid = 'transactions'::regclass and a.attname = 'idempotency_key')
    loop
        execute format('alter table transactions drop constraint %I', existing.conname);
    end loop;
end $$;

do $$
declare leftover record;
begin
    for leftover in
        select indexname from pg_indexes
         where schemaname = current_schema()
           and tablename = 'transactions'
           and indexdef like 'CREATE UNIQUE INDEX%'
           and indexdef like '%(idempotency_key)%'
    loop
        execute format('drop index if exists %I', leftover.indexname);
    end loop;
end $$;

alter table transactions drop constraint if exists uk_transactions_customer_idempotency;
alter table transactions
    add constraint uk_transactions_customer_idempotency unique (customer_id, idempotency_key);

do $$
declare existing record;
begin
    for existing in
        select conname from pg_constraint
         where conrelid = 'bill_payments'::regclass
           and contype = 'u'
           and conkey = (select array_agg(a.attnum) from pg_attribute a
                          where a.attrelid = 'bill_payments'::regclass and a.attname = 'idempotency_key')
    loop
        execute format('alter table bill_payments drop constraint %I', existing.conname);
    end loop;
end $$;

do $$
declare leftover record;
begin
    for leftover in
        select indexname from pg_indexes
         where schemaname = current_schema()
           and tablename = 'bill_payments'
           and indexdef like 'CREATE UNIQUE INDEX%'
           and indexdef like '%(idempotency_key)%'
    loop
        execute format('drop index if exists %I', leftover.indexname);
    end loop;
end $$;

alter table bill_payments drop constraint if exists uk_bill_payments_customer_idempotency;
alter table bill_payments
    add constraint uk_bill_payments_customer_idempotency unique (customer_id, idempotency_key);

-- The payment is written down before the money is asked for, so a row can exist that has not
-- been paid yet: its paid_at is empty until the debit comes back. Only completed payments carry
-- a time, and only those are listed as history.
alter table bill_payments alter column paid_at drop not null;
