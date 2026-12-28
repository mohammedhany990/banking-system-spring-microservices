-- A notice about a payment that failed carries the reason as a code, not as a sentence, so a
-- screen can say it in the reader's language. Notices that cannot fail leave it empty.
alter table notifications add column if not exists reason_code varchar(255);
