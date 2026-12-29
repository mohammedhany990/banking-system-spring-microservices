-- A database this service did not create was built by Hibernate, which wrote a check constraint
-- naming the words of the day around every enum column. The first migration that renames one of
-- those words then fails on the first row that carries one, and Flyway stops the service before
-- it can ever reach a later migration - so a corrective migration cannot repair it, only something
-- that runs before the migrations can. This is that: it takes those constraints away first, and it
-- is a no-op on a database this repository created, where they never existed.
do $$
declare
    legacy record;
begin
    if to_regclass('public.transactions') is null then
        return;
    end if;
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
