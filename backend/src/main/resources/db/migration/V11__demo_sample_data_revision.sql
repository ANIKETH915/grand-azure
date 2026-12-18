-- Additive migration revising newly provisioned demo workspace sample data to minimal interactive starter records
-- and adding explicit sample-record identification metadata. Preserves V1-V10 and existing active/private records.
CREATE TABLE grandazure_demo.sample_records (
    workspace_id UUID NOT NULL REFERENCES grandazure_demo.workspaces(workspace_id) ON DELETE CASCADE,
    entity_type VARCHAR(32) NOT NULL CHECK (entity_type IN ('ROOM', 'GUEST', 'BOOKING', 'FOLIO', 'PAYMENT', 'INVOICE', 'SERVICE')),
    record_id BIGINT NOT NULL,
    PRIMARY KEY (workspace_id, entity_type, record_id)
);
REVOKE ALL ON TABLE grandazure_demo.sample_records FROM PUBLIC;

CREATE OR REPLACE FUNCTION grandazure_demo.seed_workspace_data(s text) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE
    v_wid uuid;
    v_today date := (pg_catalog.clock_timestamp() AT TIME ZONE 'Asia/Kolkata')::date;
    v_ci date;
    v_co date;
    v_rid_std bigint;
    v_rid_dlx bigint;
    v_rid_ste bigint;
    v_rid_lux bigint;
    v_gid_1 bigint;
    v_gid_2 bigint;
    v_gid_3 bigint;
    v_sid bigint;
    v_bid_done bigint;
    v_pid bigint;
    v_inv_id bigint;
    v_bid_in bigint;
    v_bid_conf bigint;
    v_rtotal numeric(14,2) := 6400.00;
    v_rtax numeric(14,2) := 768.00;
    v_tot numeric(14,2) := 7168.00;
    v_pay_ts timestamptz;
    v_snap text;
BEGIN
    IF s IS NULL OR s !~ '^ga_dw_[0-9a-f]{32}$' THEN
        RAISE EXCEPTION 'Invalid demo workspace schema name';
    END IF;
    v_wid := pg_catalog.substr(s, 7)::uuid;

    -- Essential hotel configuration required by Billing, Invoices & Settings modules
    EXECUTE format($q$
        INSERT INTO %I.app_settings(setting_key, setting_value) VALUES
            ('hotel_name', 'Grand Azure Demo Resort'),
            ('currency', 'INR'),
            ('hotel_address', '14 Marine Promenade, Colaba, Mumbai 400001'),
            ('hotel_tax_id', '27DEMO00000A1Z5'),
            ('room_tax_pct', '12.00'),
            ('check_in_time', '14:00'),
            ('check_out_time', '11:00')
        ON CONFLICT (setting_key) DO UPDATE SET setting_value = excluded.setting_value
    $q$, s);

    -- Essential service catalog entries so Staff & Admin visitors can test posting folio charges
    EXECUTE format(
        'INSERT INTO %I.ga_service_catalog(name, category, price, tax_pct, active) VALUES ($1, $2, $3, $4, true) RETURNING id',
        s
    ) INTO v_sid USING 'Artisanal Breakfast Buffet', 'Dining', 750.00::numeric, 5.00::numeric;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'SERVICE', v_sid);

    EXECUTE format(
        'INSERT INTO %I.ga_service_catalog(name, category, price, tax_pct, active) VALUES ($1, $2, $3, $4, true) RETURNING id',
        s
    ) INTO v_sid USING 'Airport Sedan Transfer', 'Transport', 1800.00::numeric, 5.00::numeric;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'SERVICE', v_sid);

    -- 4 sample rooms with different room types
    EXECUTE format(
        'INSERT INTO %I.rooms(room_number, room_type, floor, price, capacity, status) VALUES ($1, $2, $3, $4, $5, $6) RETURNING room_id',
        s
    ) INTO v_rid_std USING '101', 'STANDARD', 1, 3200.00::numeric, 2, 'AVAILABLE';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'ROOM', v_rid_std);

    EXECUTE format(
        'INSERT INTO %I.rooms(room_number, room_type, floor, price, capacity, status) VALUES ($1, $2, $3, $4, $5, $6) RETURNING room_id',
        s
    ) INTO v_rid_dlx USING '201', 'DELUXE', 2, 4800.00::numeric, 2, 'AVAILABLE';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'ROOM', v_rid_dlx);

    EXECUTE format(
        'INSERT INTO %I.rooms(room_number, room_type, floor, price, capacity, status) VALUES ($1, $2, $3, $4, $5, $6) RETURNING room_id',
        s
    ) INTO v_rid_ste USING '301', 'SUITE', 3, 8500.00::numeric, 3, 'OCCUPIED';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'ROOM', v_rid_ste);

    EXECUTE format(
        'INSERT INTO %I.rooms(room_number, room_type, floor, price, capacity, status) VALUES ($1, $2, $3, $4, $5, $6) RETURNING room_id',
        s
    ) INTO v_rid_lux USING '401', 'LUXURY_SUITE', 4, 13500.00::numeric, 4, 'AVAILABLE';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'ROOM', v_rid_lux);

    -- 3 fictional sample guests
    EXECUTE format(
        'INSERT INTO %I.customers(full_name, email, phone, address) VALUES ($1, $2, $3, $4) RETURNING customer_id',
        s
    ) INTO v_gid_1 USING 'Aarav Kulkarni', 'aarav.kulkarni@demo.grandazure.invalid', '+91 98200 10001', '12 Prabhat Road, Pune';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'GUEST', v_gid_1);

    EXECUTE format(
        'INSERT INTO %I.customers(full_name, email, phone, address) VALUES ($1, $2, $3, $4) RETURNING customer_id',
        s
    ) INTO v_gid_2 USING 'Meera Nair', 'meera.nair@demo.grandazure.invalid', '+91 98200 10002', '44 Panampilly Nagar, Kochi';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'GUEST', v_gid_2);

    EXECUTE format(
        'INSERT INTO %I.customers(full_name, email, phone, address) VALUES ($1, $2, $3, $4) RETURNING customer_id',
        s
    ) INTO v_gid_3 USING 'Rohan Deshmukh', 'rohan.deshmukh@demo.grandazure.invalid', '+91 98200 10003', '8 Worli Sea Face, Mumbai';
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'GUEST', v_gid_3);

    -- Reservation 1: Completed historical stay with supporting folio, 1 settled payment and 1 immutable invoice
    v_ci := v_today - 5;
    v_co := v_today - 3;
    v_pay_ts := (v_co::timestamp + interval '10 hours') AT TIME ZONE 'Asia/Kolkata';

    EXECUTE format(
        'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, 2, 3200.00, $5, ''CHECKED_OUT'', ''PAID'', true) RETURNING booking_id',
        s
    ) INTO v_bid_done USING v_gid_1, v_rid_std, v_ci, v_co, v_rtotal;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'BOOKING', v_bid_done);

    EXECUTE format('INSERT INTO %I.ga_folios(booking_id, room_tax_pct) VALUES ($1, 12.00)', s) USING v_bid_done;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'FOLIO', v_bid_done);

    EXECUTE format(
        'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, ''UPI'', $2, ''DEMO-TXN-HIST-0001'', $3, $4) RETURNING payment_id',
        s
    ) INTO v_pid USING v_bid_done, v_tot, v_pay_ts, '20000000-0000-4000-8000-000000000001'::uuid;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'PAYMENT', v_pid);

    v_snap := format(
        E'Grand Azure Demo Resort\n14 Marine Promenade, Colaba, Mumbai 400001\nTax ID: 27DEMO00000A1Z5\nGuest invoice / statement | Reservation #%s\nGuest: Aarav Kulkarni | Room: 101\nStay: %s to %s\nRoom Type: STANDARD | Phone: +91 98200 10001 | Email: aarav.kulkarni@demo.grandazure.invalid\nIssued: %s (IST)\n\nRoom 101 | %s to %s\n  Gross INR %s | Discount INR 0.00 | Tax 12.00%%: INR %s | Total INR %s\n\nSubtotal: INR %s\nDiscount: INR 0.00\nTax: INR %s\nTotal: INR %s\nPayments: INR %s\nRefunds: INR 0.00\nBalance: INR 0.00\nUPI | INR %s | %s\n',
        v_bid_done, v_ci, v_co, v_co,
        v_ci, v_co, to_char(v_rtotal,'FM999999990.00'), to_char(v_rtax,'FM999999990.00'), to_char(v_tot,'FM999999990.00'),
        to_char(v_rtotal,'FM999999990.00'), to_char(v_rtax,'FM999999990.00'), to_char(v_tot,'FM999999990.00'), to_char(v_tot,'FM999999990.00'),
        to_char(v_tot,'FM999999990.00'), v_pay_ts
    );

    EXECUTE format(
        'INSERT INTO %I.ga_invoices(booking_id, issued_at, snapshot, total, actor_id) VALUES ($1, $2, $3, $4, 1) RETURNING id',
        s
    ) INTO v_inv_id USING v_bid_done, v_pay_ts, v_snap, v_tot;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'INVOICE', v_inv_id);

    -- Reservation 2: Active checked-in stay on Suite 301 (due departure today so billing/checkout can be exercised immediately)
    EXECUTE format(
        'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, 2, 8500.00, 8500.00, ''CHECKED_IN'', ''PENDING'', true) RETURNING booking_id',
        s
    ) INTO v_bid_in USING v_gid_2, v_rid_ste, v_today - 1, v_today;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'BOOKING', v_bid_in);

    -- Reservation 3: Confirmed upcoming arrival today on Deluxe 201 (check-in / modify / cancel ready)
    EXECUTE format(
        'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, 2, 4800.00, 9600.00, ''CONFIRMED'', ''PENDING'', true) RETURNING booking_id',
        s
    ) INTO v_bid_conf USING v_gid_3, v_rid_dlx, v_today, v_today + 2;
    INSERT INTO grandazure_demo.sample_records(workspace_id, entity_type, record_id) VALUES (v_wid, 'BOOKING', v_bid_conf);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.seed_workspace_data(text) FROM PUBLIC;
