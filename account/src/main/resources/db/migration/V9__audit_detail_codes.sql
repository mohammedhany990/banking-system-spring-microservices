alter table account_audit_events add column if not exists details_code varchar(64);
alter table account_audit_events add column if not exists details_param varchar(255);
