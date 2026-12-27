-- message is a full notification body, and the password reset email carries an HTML
-- document, so 255 characters is not enough.
alter table notifications alter column message type text;
