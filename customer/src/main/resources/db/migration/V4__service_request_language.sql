-- A service request remembers the language it was filed in, so the bank's answer comes back in
-- the language the customer was reading when they asked. Rows that predate this column were
-- filed before the bank tracked it, and English is what those customers saw.
alter table cheque_book_requests add column if not exists language varchar(8) not null default 'en';
alter table support_tickets add column if not exists language varchar(8) not null default 'en';
