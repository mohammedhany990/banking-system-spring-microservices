-- The same as the transaction service's: a database this service did not create carries a check
-- constraint around the status column, written by Hibernate with the words of the day, and the
-- migration that closes an approved loan writes a word that constraint has never heard of. It goes
-- first so the migration can run, and it is a no-op on a database this repository created.
do $$
declare
    legacy record;
begin
    if to_regclass('public.loans') is null then
        return;
    end if;
    for legacy in
        select con.conname
          from pg_constraint con
          join pg_class rel on rel.oid = con.conrelid
          join pg_attribute att on att.attrelid = rel.oid and att.attnum = any (con.conkey)
         where rel.relname = 'loans'
           and con.contype = 'c'
           and att.attname = 'status'
    loop
        execute format('alter table loans drop constraint %I', legacy.conname);
    end loop;
end
$$;
