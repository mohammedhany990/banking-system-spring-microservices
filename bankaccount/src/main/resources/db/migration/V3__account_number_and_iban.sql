-- Real account numbers and IBANs. Existing rows are renumbered by AccountNumberBackfill,
-- which keeps the old value in legacy_account_number so saved beneficiaries still resolve.
create sequence if not exists account_number_seq start with 1 increment by 1;

alter table bank_accounts add column if not exists iban varchar(34) unique;
alter table bank_accounts add column if not exists legacy_account_number varchar(255);

create index if not exists idx_bank_accounts_legacy_account_number
    on bank_accounts (legacy_account_number);
