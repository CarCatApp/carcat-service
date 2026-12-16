-- Reply target on a chat message. Null means a normal message.
-- Hibernate ddl-auto=update also adds this column. Not run on boot.
ALTER TABLE booking_messages ADD COLUMN IF NOT EXISTS reply_to_message_id bigint;
