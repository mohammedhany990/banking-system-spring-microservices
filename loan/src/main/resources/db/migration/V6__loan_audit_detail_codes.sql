alter table loan_audit_events add column if not exists details_code varchar(64);
alter table loan_audit_events add column if not exists details_param varchar(255);
alter table loan_audit_events add column if not exists details_param_2 varchar(255);
