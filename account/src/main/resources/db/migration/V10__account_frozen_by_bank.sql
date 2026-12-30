alter table accounts add column if not exists deactivated_by varchar(16);

comment on column accounts.deactivated_by is 'Who turned the account off: BANK or CUSTOMER. Null while the account is on, and null on every row written before this column existed.';
