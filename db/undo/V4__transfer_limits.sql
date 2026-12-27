-- Undo of V4. Dropping the direction column loses which side each past transfer was on; the rows
-- themselves, their amounts and their references stay.
drop table if exists transfer_limits;
alter table transactions drop column if exists direction;
