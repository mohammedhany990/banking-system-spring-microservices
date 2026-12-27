-- A scheduled transfer is claimed before it is sent, so a second instance cannot send the same one
-- at the same time. The claim is the status change plus the moment it was taken: a claim left
-- behind by a process that died is put back for a retry, and the send is idempotent by its own key,
-- so a retry cannot move the money twice.
alter table scheduled_transfers add column if not exists claimed_at timestamp(6);

create index if not exists idx_scheduled_transfers_claim on scheduled_transfers (status, claimed_at);
