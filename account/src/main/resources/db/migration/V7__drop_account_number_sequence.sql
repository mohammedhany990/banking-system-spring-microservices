-- Account numbers are drawn at random now, so the sequence that used to hand them out in a
-- line is gone. Nothing reads it: an account that already has its number keeps it, and the
-- old value of a renumbered account is still in legacy_account_number.
drop sequence if exists account_number_seq;
