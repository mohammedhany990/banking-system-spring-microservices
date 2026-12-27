-- Undo of V6. The transactions themselves are untouched; only the recorded counterparty is lost.
alter table transactions drop column if exists counterparty_account_number;
