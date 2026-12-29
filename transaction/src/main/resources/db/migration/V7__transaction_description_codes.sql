-- A row's description was a sentence the service composed in English, printed as written on a
-- statement that the customer may be reading in Arabic. The row now keeps the code and the values
-- behind that sentence as well, so the screen and the printed statement can write it in the
-- reader's language. Rows written before this keep their sentence and print exactly as they did.
alter table transactions add column if not exists description_code varchar(64);
alter table transactions add column if not exists description_param varchar(120);
alter table transactions add column if not exists description_param2 varchar(120);
