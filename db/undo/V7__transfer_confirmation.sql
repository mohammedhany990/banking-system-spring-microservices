-- Undo of V7. Any transfer waiting on a code loses its challenge and has to be started again;
-- transfers that already went out are untouched.
drop table if exists transfer_confirmations;
alter table transfer_limits drop column if exists confirm_transfers;
