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
