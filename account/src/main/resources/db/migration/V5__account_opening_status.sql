-- Account opening becomes a process with a state. Every account that already exists was opened
-- and in use, so it comes out OPEN: nobody's working account may turn into a review case
-- because of a migration.
alter table accounts add column opening_status varchar(32) not null default 'OPEN';
alter table accounts add column decision_reason varchar(500);
alter table accounts add column decided_by varchar(120);
alter table accounts add column decided_at timestamp(6);
