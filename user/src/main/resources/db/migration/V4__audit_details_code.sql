-- An audit row carried one sentence, written in English where the event happened, so the admin
-- screen printed English inside the Arabic interface. The row now also carries a stable name for
-- that sentence and one parameter it needs, and the sentence is composed where it is read. Rows
-- written before this keep their sentence and have no name, which is how a reader can tell.
alter table audit_log add column if not exists details_code varchar(64);
alter table audit_log add column if not exists details_param varchar(200);
