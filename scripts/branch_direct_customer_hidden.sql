-- Customer hides a branch chat from their own list. Partner inbox and messages stay.
-- Hibernate ddl-auto=update also adds this column. Not run on boot.
ALTER TABLE branch_direct_conversations ADD COLUMN IF NOT EXISTS customer_hidden_at TIMESTAMP WITH TIME ZONE;
