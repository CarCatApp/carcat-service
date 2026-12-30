-- Mobile banner list percent mode. Hibernate ddl-auto=update also creates the table.
-- Not run on boot. A missing row means the list returns every banner.
-- percent_mode: all | with | without

CREATE TABLE IF NOT EXISTS banner_list_settings (
    id BIGINT PRIMARY KEY,
    percent_mode VARCHAR(16) NOT NULL
);
