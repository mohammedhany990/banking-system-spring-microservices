-- Runs before any migration, on every start, and never records a version of its own.
--
-- A table built by an older release carries a check constraint that names the words that release
-- used, and a later migration that renames one of those words fails on the first row that has it:
-- "new row for relation transactions violates check constraint transactions_status_check". The
-- constraint therefore has to go before the migrations run, and it cannot be dropped from inside
-- the migration that renames the word: editing a migration that has already been applied changes
-- its checksum, and Flyway refuses to start against every database that ran the old bytes, which
-- is every real deployment. Dropping it here keeps each applied migration's bytes untouched.
do $$
declare
    legacy record;
begin
    for legacy in
        select con.conname, rel.relname
          from pg_constraint con
          join pg_class rel on rel.oid = con.conrelid
          join pg_attribute att on att.attrelid = rel.oid and att.attnum = any (con.conkey)
         where rel.relname in ('transactions', 'loans')
           and con.contype = 'c'
           and att.attname = 'status'
    loop
        execute format('alter table %I drop constraint %I', legacy.relname, legacy.conname);
    end loop;
end
$$;
