-- The account on the other side of a transfer, recorded when the transfer is written, so a
-- transfer history can show it without asking the account service once per row. Rows written
-- before this column existed stay null: their counterparty was never recorded and is not
-- guessed here.
alter table transactions add column if not exists counterparty_account_number varchar(255);
