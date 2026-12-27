-- The unique constraint named its columns customerId and accountNumber, which are not
-- the physical column names, so it was never created.
do $$
begin
    if not exists (
        select 1 from pg_constraint where conname = 'uk_beneficiaries_customer_account'
    ) then
        alter table beneficiaries
            add constraint uk_beneficiaries_customer_account unique (customer_id, account_number);
    end if;
end $$;
