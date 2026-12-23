-- Additive migration. Booked dates, payments, invoices and closings already recorded are not changed.
--   actual_check_in / actual_check_out  when the guest really arrived and left (NULL for older stays)
--   room_held_until                     last night boundary the room is kept for: the booked departure,
--                                       or the real one when the guest left early
--   business_date                       the hotel day a payment, refund or invoice counts towards.
--                                       NULL on older rows means the calendar day of the record in India.
CREATE FUNCTION pg_temp.add_actual_stay(s text) RETURNS void LANGUAGE plpgsql AS $$
DECLARE guard text;
BEGIN
    EXECUTE format('ALTER TABLE %I.bookings
        ADD COLUMN actual_check_in TIMESTAMPTZ,
        ADD COLUMN actual_check_out TIMESTAMPTZ,
        ADD COLUMN room_held_until DATE GENERATED ALWAYS AS (
            GREATEST(check_in, LEAST(check_out, COALESCE((actual_check_out AT TIME ZONE ''Asia/Kolkata'')::date, check_out)))) STORED,
        ADD CONSTRAINT chk_actual_stay CHECK (actual_check_out IS NULL OR actual_check_in IS NULL OR actual_check_out >= actual_check_in)', s);
    SELECT conname INTO STRICT guard FROM pg_constraint
        WHERE conrelid = format('%I.bookings', s)::regclass AND contype = 'x';
    EXECUTE format('ALTER TABLE %I.bookings DROP CONSTRAINT %I', s, guard);
    -- Same guard as V2, on the nights the room is really held. Nights after an early departure can be sold again.
    EXECUTE format('ALTER TABLE %I.bookings ADD CONSTRAINT ex_bookings_room_dates
        EXCLUDE USING gist (room_id WITH =, daterange(check_in, room_held_until, ''[)'') WITH &&)
        WHERE (booking_status IN (''CONFIRMED'',''CHECKED_IN'',''CHECKED_OUT''))', s);
    EXECUTE format('ALTER TABLE %I.payments ADD COLUMN business_date DATE', s);
    EXECUTE format('ALTER TABLE %I.ga_refunds ADD COLUMN business_date DATE', s);
    EXECUTE format('ALTER TABLE %I.ga_invoices ADD COLUMN business_date DATE', s);
END;
$$;

SELECT pg_temp.add_actual_stay('public');
-- Demo workspaces that are open during the upgrade keep working; new ones copy the public tables.
SELECT pg_temp.add_actual_stay('ga_dw_' || replace(workspace_id::text, '-', '')) FROM grandazure_demo.provisioned;

DROP FUNCTION pg_temp.add_actual_stay(text);
