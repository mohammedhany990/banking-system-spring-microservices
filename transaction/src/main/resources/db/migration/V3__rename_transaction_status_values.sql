-- The stored state is the domain state, so the words in the table are the words the API and
-- the screens use. A completed transaction was stored as SUCCESS and a refused one as FAILED;
-- they are COMPLETED and REJECTED now. PENDING and REVERSED are unchanged. No row is added,
-- removed or reordered: only the label in this column changes.
update transactions set status = 'COMPLETED' where status = 'SUCCESS';
update transactions set status = 'REJECTED'  where status = 'FAILED';
