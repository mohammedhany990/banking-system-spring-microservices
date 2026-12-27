-- The destination a standing order pays, recorded when the order is written so the screen can
-- show it without asking the account service for every row. The day the customer meant is kept
-- apart from the date the next run falls on, so a monthly order on the 31st stays on the 31st
-- instead of drifting to the 28th after one short month.
alter table standing_orders add column if not exists to_account_number varchar(255);
alter table standing_orders add column if not exists to_account_name varchar(255);
alter table standing_orders add column if not exists scheduled_day integer;

-- A failed run keeps the reason it failed and when, so the customer sees why instead of a number.
alter table standing_orders add column if not exists last_failure_reason varchar(255);
alter table standing_orders add column if not exists last_failure_at timestamptz;

-- The claim a run takes before it pays. Two instances of the scheduler, or a retried run, cannot
-- both hold it; a claim left behind by a crash goes stale after ten minutes.
alter table standing_orders add column if not exists claimed_at timestamptz;
alter table standing_orders add column if not exists claimed_by varchar(255);

-- Orders written before this column existed keep the day of their next run: the day they were
-- first set for is no longer stored anywhere, and this is the closest record of it.
update standing_orders set scheduled_day = extract(day from next_execution_date)
where frequency = 'MONTHLY' and scheduled_day is null;
