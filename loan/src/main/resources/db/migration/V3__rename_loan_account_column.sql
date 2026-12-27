-- The loan's account column follows the concept: bank_account_id is account_id now.
alter table if exists loans rename column bank_account_id to account_id;
