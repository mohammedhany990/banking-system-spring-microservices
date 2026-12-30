alter table accounts add column if not exists deactivated_by varchar(16);

comment on column accounts.deactivated_by is 'Who turned the account off: BANK or CUSTOMER. One active flag was doing two jobs - the bank closing an account and the customer parking one - and a customer could switch back on what the bank had switched off. Null while the account is on, and null on rows written before this column existed.';
