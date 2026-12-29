-- A refresh token that was rotated away points at the one that replaced it, so a replayed token can
-- be followed to the family it belongs to. The column is in the baseline as it is released today;
-- this migration is for a database that was created from the bytes the baseline carried for the
-- thirteen minutes between its first commit and that column being added, which is the only window
-- in which it could be missing. It does nothing anywhere else.
alter table refresh_tokens add column if not exists replaced_by_id bigint;
