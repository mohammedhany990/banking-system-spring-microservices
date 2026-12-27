-- Undo of V5. A transfer that was scheduled and has not run yet is lost with the table; one that
-- already ran also wrote its transaction rows, and those stay.
drop table if exists scheduled_transfers;
