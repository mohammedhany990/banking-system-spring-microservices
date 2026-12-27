-- Undo of V8. The transfers and their outcomes stay; only the record of when a claim was taken is
-- lost, so a row left mid-send can no longer be told apart from one that is being sent right now.
drop index if exists idx_scheduled_transfers_claim;
alter table scheduled_transfers drop column if exists claimed_at;
