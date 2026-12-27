-- Where the bank stands on this customer. FROZEN keeps them signed in but stops money moving on
-- their accounts; SUSPENDED stops them signing in at all. The reason and who set it are kept on
-- the row, and the admin action itself is recorded in the audit log the admin area reads.
alter table customers add column if not exists status varchar(20) not null default 'ACTIVE';
alter table customers add column if not exists status_reason varchar(500);
alter table customers add column if not exists status_changed_by varchar(255);
alter table customers add column if not exists status_changed_at timestamp(6) with time zone;

create index if not exists customers_status_idx on customers (status);
