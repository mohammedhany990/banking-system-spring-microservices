-- Puts the previous labels back. Flyway community does not run undo scripts, so this is kept
-- beside the migration for a manual rollback and is exercised by the migration proof:
--   docker compose exec -T postgres psql -U banking -d transaction -f - < db/undo/V3__...sql
update transactions set status = 'SUCCESS' where status = 'COMPLETED';
update transactions set status = 'FAILED'  where status = 'REJECTED';
