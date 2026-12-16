-- Most selected flag on a branch's own individual service. Default false.
-- Hibernate ddl-auto=update also adds the column. Not run on boot.
ALTER TABLE branch_individual_services
    ADD COLUMN IF NOT EXISTS most_selected boolean NOT NULL DEFAULT false;
