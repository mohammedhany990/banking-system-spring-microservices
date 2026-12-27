-- The service, the module and the concept are called account now. The table follows.
alter table if exists bank_accounts rename to accounts;
alter index if exists idx_bank_accounts_legacy_account_number rename to idx_accounts_legacy_account_number;
