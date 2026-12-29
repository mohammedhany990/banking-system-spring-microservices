-- The facts behind a notice, kept on the row as name/value pairs.
--
-- A notice used to keep only the English sentence the sender composed, and the inbox replaced that
-- sentence with a generic line because it had nothing else to go on. With the facts kept here the
-- screen can write the sentence itself, in the reader's language, with the amount and the account
-- in it. Notices written before this column existed keep their sentence and read as they did.
alter table notifications add column if not exists detail_params varchar(1000);
