-- GiST exclusion is enforced by PostgreSQL even under concurrent inserts.
-- [) permits same-day turnover. Cancelled reservations do not block inventory.
CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public;
ALTER TABLE bookings ADD CONSTRAINT ex_bookings_room_dates
    EXCLUDE USING gist (room_id WITH =, daterange(check_in, check_out, '[)') WITH &&)
    WHERE (booking_status IN ('CONFIRMED','CHECKED_IN','CHECKED_OUT'));
