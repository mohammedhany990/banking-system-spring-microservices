-- Back to one key space for the whole bank. A pending payment cannot be stored once paid_at is
-- required again, so any row that never completed is removed first: it is the record of an
-- attempt, not of a payment.
delete from bill_payments where paid_at is null;

alter table bill_payments alter column paid_at set not null;

alter table bill_payments drop constraint if exists uk_bill_payments_customer_idempotency;
alter table bill_payments add constraint bill_payments_idempotency_key_key unique (idempotency_key);

alter table transactions drop constraint if exists uk_transactions_customer_idempotency;
alter table transactions add constraint transactions_idempotency_key_key unique (idempotency_key);
alter table transactions drop column if exists customer_id;
