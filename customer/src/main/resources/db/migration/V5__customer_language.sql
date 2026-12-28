-- The language this customer reads the bank in. Every message the bank emails is written in it:
-- an Arabic customer gets an Arabic email rather than an English one inside Arabic trim, and the
-- customer can change it from the app. Anything that is not Arabic reads as English, which is
-- what every message was before the bank had a second language.
alter table customers add column if not exists preferred_language varchar(5) not null default 'en';

alter table customers drop constraint if exists customers_preferred_language_check;
alter table customers add constraint customers_preferred_language_check
    check (preferred_language in ('en', 'ar'));
