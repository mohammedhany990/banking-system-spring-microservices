-- The stored state is the domain state, so the words in the table are the words the API and
-- the screens use. A completed transaction was stored as SUCCESS and a refused one as FAILED;
-- they are COMPLETED and REJECTED now. PENDING and REVERSED are unchanged.
--
-- A table this version's predecessor built carries a check constraint naming the words of that
-- version, and a rename the constraint has never heard of fails on the first row that has one:
-- "new row for relation transactions violates check constraint transactions_status_check". So the
-- constraint goes first and nothing is put back, because a database created from this baseline
-- never had one and an upgraded database has to end up the same as a fresh one.
do $$
declare
    legacy record;
begin
    for legacy in
        select con.conname
          from pg_constraint con
          join pg_class rel on rel.oid = con.conrelid
          join pg_attribute att on att.attrelid = rel.oid and att.attnum = any (con.conkey)
         where rel.relname = 'transactions'
           and con.contype = 'c'
           and att.attname = 'status'
    loop
        execute format('alter table transactions drop constraint %I', legacy.conname);
    end loop;
end
$$;

update transactions set status = 'COMPLETED' where status = 'SUCCESS';
update transactions set status = 'REJECTED'  where status = 'FAILED';
