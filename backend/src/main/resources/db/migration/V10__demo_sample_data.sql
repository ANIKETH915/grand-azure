-- Demo sample data and enforced 100-reservation workspace limit (additive; preserves V1-V9).
CREATE OR REPLACE FUNCTION grandazure_demo.seed_workspace_data(s text) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE
    v_today date := (pg_catalog.clock_timestamp() AT TIME ZONE 'Asia/Kolkata')::date;
    v_yday date := ((pg_catalog.clock_timestamp() AT TIME ZONE 'Asia/Kolkata')::date - 1);
    v_rooms text[][] := ARRAY[
        ['101','STANDARD','1','3200.00','2','AVAILABLE'],
        ['102','STANDARD','1','3400.00','2','AVAILABLE'],
        ['103','STANDARD','1','3500.00','2','AVAILABLE'],
        ['104','STANDARD','1','3600.00','2','OCCUPIED'],
        ['105','STANDARD','1','3800.00','2','CLEANING'],
        ['201','DELUXE','2','4800.00','2','AVAILABLE'],
        ['202','DELUXE','2','5000.00','2','AVAILABLE'],
        ['203','DELUXE','2','5200.00','2','AVAILABLE'],
        ['204','DELUXE','2','5400.00','2','OCCUPIED'],
        ['205','DELUXE','2','5500.00','3','OCCUPIED'],
        ['206','DELUXE','2','5600.00','3','MAINTENANCE'],
        ['301','SUITE','3','8500.00','3','AVAILABLE'],
        ['302','SUITE','3','8800.00','3','AVAILABLE'],
        ['303','SUITE','3','9200.00','3','OCCUPIED'],
        ['304','SUITE','3','9500.00','3','CLEANING'],
        ['401','LUXURY_SUITE','4','13500.00','4','AVAILABLE'],
        ['402','LUXURY_SUITE','4','14200.00','4','AVAILABLE'],
        ['403','LUXURY_SUITE','4','15000.00','4','OCCUPIED'],
        ['501','PRESIDENTIAL_SUITE','5','22000.00','4','AVAILABLE'],
        ['502','PRESIDENTIAL_SUITE','5','24500.00','4','MAINTENANCE']
    ];
    v_guests text[][] := ARRAY[
        ['Aarav Kulkarni','aarav.kulkarni@demo.grandazure.invalid','+91 98200 10001','12 Prabhat Road, Pune'],
        ['Meera Nair','meera.nair@demo.grandazure.invalid','+91 98200 10002','44 Panampilly Nagar, Kochi'],
        ['Rohan Deshmukh','rohan.deshmukh@demo.grandazure.invalid','+91 98200 10003','8 Worli Sea Face, Mumbai'],
        ['Ananya Iyer','ananya.iyer@demo.grandazure.invalid','+91 98200 10004','19 Boat Club Road, Chennai'],
        ['Kabir Malhotra','kabir.malhotra@demo.grandazure.invalid','+91 98200 10005','27 Vasant Vihar, New Delhi'],
        ['Divya Menon','divya.menon@demo.grandazure.invalid','+91 98200 10006','5 Indiranagar 100ft Rd, Bengaluru'],
        ['Vikramaditya Rao','vikram.rao@demo.grandazure.invalid','+91 98200 10007','61 Jubilee Hills, Hyderabad'],
        ['Nandini Chatterjee','nandini.c@demo.grandazure.invalid','+91 98200 10008','33 Ballygunge Circular Rd, Kolkata'],
        ['Siddharth Joshi','siddharth.joshi@demo.grandazure.invalid','+91 98200 10009','15 Civil Lines, Jaipur'],
        ['Priyanka Kapoor','priyanka.kapoor@demo.grandazure.invalid','+91 98200 10010','9 Sector 17, Chandigarh'],
        ['Arjun Sen','arjun.sen@demo.grandazure.invalid','+91 98200 10011','71 Alipore Road, Kolkata'],
        ['Kavya Subramanian','kavya.sub@demo.grandazure.invalid','+91 98200 10012','22 Race Course Rd, Coimbatore'],
        ['Devansh Patel','devansh.patel@demo.grandazure.invalid','+91 98200 10013','18 Satellite Rd, Ahmedabad'],
        ['Ishita Verma','ishita.verma@demo.grandazure.invalid','+91 98200 10014','41 Gomti Nagar, Lucknow'],
        ['Neeraj Krishnan','neeraj.k@demo.grandazure.invalid','+91 98200 10015','11 Kowdiar Ave, Thiruvananthapuram']
    ];
    -- Each entry: [cust_idx, room_idx, in_off, out_off, gcount, bstatus, pstatus, billed, svc_idx, qty, pay_method]
    v_hist integer[][] := ARRAY[
        [1,  1, -45, -42, 2],
        [2,  2, -38, -35, 2],
        [3,  6, -30, -27, 2],
        [4,  7, -25, -22, 2],
        [5, 12, -19, -16, 2],
        [6, 16, -14, -11, 3],
        [7, 19, -10,  -7, 2],
        [8,  3,  -6,  -4, 2],
        [9,  5,  -2,   0, 1],
        [10,15,  -3,   0, 2]
    ];
    v_methods text[] := ARRAY['UPI','CREDIT_CARD','DEBIT_CARD','NET_BANKING','CASH','CREDIT_CARD','NET_BANKING','UPI','CASH','DEBIT_CARD'];
    v_svcs text[][] := ARRAY[
        ['Airport Sedan Transfer','Transport','1800.00','5.00'],
        ['Artisanal Breakfast Buffet','Dining','750.00','5.00'],
        ['Ayurveda Spa Therapy','Wellness','3200.00','18.00'],
        ['Express Steam Laundry','Housekeeping','450.00','12.00'],
        ['Late Checkout Privilege','Front Desk','2000.00','12.00'],
        ['Private In-Room Dining','Dining','1400.00','5.00']
    ];
    -- Active in-house (CHECKED_IN): [cust_idx, room_idx, in_off, out_off, gcount]
    v_inhouse integer[][] := ARRAY[
        [11,  4, -2, 0, 2],
        [12,  9, -1, 1, 2],
        [13, 10, -1, 2, 2],
        [14, 14,  0, 2, 3],
        [15, 18, -2, 3, 2]
    ];
    -- Upcoming CONFIRMED reservations: [cust_idx, room_idx, in_off, out_off, gcount]
    v_confirmed integer[][] := ARRAY[
        [1,  1, 0, 2, 2],
        [2,  6, 0, 3, 2],
        [3, 12, 0, 1, 2],
        [4,  2, 1, 3, 2],
        [5,  7, 1, 4, 2],
        [6, 16, 2, 5, 3],
        [7,  3, 2, 4, 2],
        [8,  8, 3, 6, 2],
        [9, 13, 3, 5, 2],
        [10,17, 4, 7, 3],
        [11,19, 5, 8, 2],
        [12, 1, 6, 9, 2]
    ];
    -- Cancelled bookings: [cust_idx, room_idx, in_off, out_off, gcount]
    v_cancelled integer[][] := ARRAY[
        [13, 11, -12, -10, 2],
        [14, 20,  -8,  -6, 2],
        [15,  8,   3,   5, 2]
    ];
    i integer;
    v_bid bigint;
    v_pid bigint;
    v_rid bigint;
    v_cid bigint;
    v_rate numeric(12,2);
    v_rnum text;
    v_rtype text;
    v_gname text;
    v_gemail text;
    v_gphone text;
    v_nights integer;
    v_ci date;
    v_co date;
    v_rtotal numeric(14,2);
    v_rtax numeric(14,2);
    v_sid bigint;
    v_sname text;
    v_scat text;
    v_sprice numeric(12,2);
    v_staxpct numeric(5,2);
    v_cgross numeric(14,2);
    v_ctax numeric(14,2);
    v_sub numeric(14,2);
    v_tax numeric(14,2);
    v_tot numeric(14,2);
    v_snap text;
    v_inv_yday numeric(14,2) := 0;
BEGIN
    -- Hotel configuration required by Billing, Invoices & Settings modules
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

    FOR i IN 1..array_length(v_rooms, 1) LOOP
        EXECUTE format(
            'INSERT INTO %I.rooms(room_number, room_type, floor, price, capacity, status) VALUES ($1, $2, $3, $4, $5, $6)',
            s
        ) USING v_rooms[i][1], v_rooms[i][2], v_rooms[i][3]::integer, v_rooms[i][4]::numeric, v_rooms[i][5]::integer, v_rooms[i][6];
    END LOOP;

    FOR i IN 1..array_length(v_guests, 1) LOOP
        EXECUTE format(
            'INSERT INTO %I.customers(full_name, email, phone, address) VALUES ($1, $2, $3, $4)',
            s
        ) USING v_guests[i][1], v_guests[i][2], v_guests[i][3], v_guests[i][4];
    END LOOP;

    FOR i IN 1..array_length(v_svcs, 1) LOOP
        EXECUTE format(
            'INSERT INTO %I.ga_service_catalog(name, category, price, tax_pct, active) VALUES ($1, $2, $3, $4, true)',
            s
        ) USING v_svcs[i][1], v_svcs[i][2], v_svcs[i][3]::numeric, v_svcs[i][4]::numeric;
    END LOOP;

    -- 10 Historical CHECKED_OUT stays with settled folios, payments and immutable invoices
    FOR i IN 1..array_length(v_hist, 1) LOOP
        v_cid := v_hist[i][1];
        v_rid := v_hist[i][2];
        v_ci := v_today + v_hist[i][3];
        v_co := v_today + v_hist[i][4];
        v_nights := v_co - v_ci;
        v_rnum := v_rooms[v_rid][1];
        v_rtype := v_rooms[v_rid][2];
        v_rate := v_rooms[v_rid][4]::numeric;
        v_gname := v_guests[v_cid][1];
        v_gemail := v_guests[v_cid][2];
        v_gphone := v_guests[v_cid][3];
        v_rtotal := round(v_rate * v_nights, 2);
        v_rtax := round(v_rtotal * 0.12, 2);

        v_sid := ((i - 1) % 6) + 1;
        v_sname := v_svcs[v_sid][1];
        v_scat := v_svcs[v_sid][2];
        v_sprice := v_svcs[v_sid][3]::numeric;
        v_staxpct := v_svcs[v_sid][4]::numeric;
        v_cgross := round(v_sprice * 1, 2);
        v_ctax := round(v_cgross * v_staxpct / 100.0, 2);
        v_sub := v_rtotal + v_cgross;
        v_tax := v_rtax + v_ctax;
        v_tot := v_sub + v_tax;

        EXECUTE format(
            'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, $5, $6, $7, ''CHECKED_OUT'', ''PAID'', true) RETURNING booking_id',
            s
        ) INTO v_bid USING v_cid, v_rid, v_ci, v_co, v_hist[i][5], v_rate, v_rtotal;

        EXECUTE format('INSERT INTO %I.ga_folios(booking_id, room_tax_pct) VALUES ($1, 12.00)', s) USING v_bid;

        EXECUTE format(
            'INSERT INTO %I.ga_charges(booking_id, service_id, description, category, quantity, unit_price, tax_pct, request_id, actor_id) VALUES ($1, $2, $3, $4, 1, $5, $6, $7, 1)',
            s
        ) USING v_bid, v_sid, v_sname, v_scat, v_sprice, v_staxpct, ('10000000-0000-4000-8000-' || lpad(i::text, 12, '0'))::uuid;

        EXECUTE format(
            'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, $2, $3, $4, ($5::timestamp + interval ''10 hours'') AT TIME ZONE ''Asia/Kolkata'', $6)',
            s
        ) USING v_bid, v_methods[i], v_tot, 'DEMO-TXN-HIST-' || lpad(i::text, 4, '0'), v_co, ('20000000-0000-4000-8000-' || lpad(i::text, 12, '0'))::uuid;

        v_snap := format(
            E'Grand Azure Demo Resort\n14 Marine Promenade, Colaba, Mumbai 400001\nTax ID: 27DEMO00000A1Z5\nGuest invoice / statement | Reservation #%s\nGuest: %s | Room: %s\nStay: %s to %s\nRoom Type: %s | Phone: %s | Email: %s\nIssued: %s (IST)\n\nRoom %s | %s to %s\n  Gross INR %s | Discount INR 0.00 | Tax 12.00%%: INR %s | Total INR %s\n%s x 1\n  Gross INR %s | Discount INR 0.00 | Tax %s%%: INR %s | Total INR %s\n\nSubtotal: INR %s\nDiscount: INR 0.00\nTax: INR %s\nTotal: INR %s\nPayments: INR %s\nRefunds: INR 0.00\nBalance: INR 0.00\n%s | INR %s | %s\n',
            v_bid, v_gname, v_rnum, v_ci, v_co, v_rtype, v_gphone, v_gemail, v_co,
            v_rnum, v_ci, v_co, to_char(v_rtotal,'FM999999990.00'), to_char(v_rtax,'FM999999990.00'), to_char(v_rtotal + v_rtax,'FM999999990.00'),
            v_sname, to_char(v_cgross,'FM999999990.00'), to_char(v_staxpct,'FM990.00'), to_char(v_ctax,'FM999999990.00'), to_char(v_cgross + v_ctax,'FM999999990.00'),
            to_char(v_sub,'FM999999990.00'), to_char(v_tax,'FM999999990.00'), to_char(v_tot,'FM999999990.00'), to_char(v_tot,'FM999999990.00'),
            v_methods[i], to_char(v_tot,'FM999999990.00'), v_co
        );

        EXECUTE format(
            'INSERT INTO %I.ga_invoices(booking_id, issued_at, snapshot, total, actor_id) VALUES ($1, ($2::timestamp + interval ''10 hours'') AT TIME ZONE ''Asia/Kolkata'', $3, $4, 1)',
            s
        ) USING v_bid, v_co, v_snap, v_tot;

        IF v_co = v_yday THEN
            v_inv_yday := v_inv_yday + v_tot;
        END IF;
    END LOOP;

    -- 5 Active In-House CHECKED_IN stays (booking #11 is due departure today with partial payment)
    FOR i IN 1..array_length(v_inhouse, 1) LOOP
        v_cid := v_inhouse[i][1];
        v_rid := v_inhouse[i][2];
        v_ci := v_today + v_inhouse[i][3];
        v_co := v_today + v_inhouse[i][4];
        v_nights := v_co - v_ci;
        v_rate := v_rooms[v_rid][4]::numeric;
        v_rtotal := round(v_rate * v_nights, 2);

        EXECUTE format(
            'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, $5, $6, $7, ''CHECKED_IN'', $8, true) RETURNING booking_id',
            s
        ) INTO v_bid USING v_cid, v_rid, v_ci, v_co, v_inhouse[i][5], v_rate, v_rtotal,
            CASE WHEN i IN (1, 2, 5) THEN 'PARTIAL' WHEN i = 3 THEN 'PAID' ELSE 'PENDING' END;

        IF i IN (1, 2, 3, 5) THEN
            EXECUTE format('INSERT INTO %I.ga_folios(booking_id, room_tax_pct) VALUES ($1, 12.00)', s) USING v_bid;
        END IF;
        IF i = 1 THEN
            EXECUTE format(
                'INSERT INTO %I.ga_charges(booking_id, service_id, description, category, quantity, unit_price, tax_pct, request_id, actor_id) VALUES ($1, 2, $2, ''Dining'', 1, 750.00, 5.00, $3, 1)',
                s
            ) USING v_bid, v_svcs[2][1], '30000000-0000-4000-8000-000000000001'::uuid;
            EXECUTE format(
                'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, ''UPI'', 5000.00, ''DEMO-TXN-STAY-0001'', ($2::timestamp + interval ''9 hours'') AT TIME ZONE ''Asia/Kolkata'', $3)',
                s
            ) USING v_bid, v_yday, '40000000-0000-4000-8000-000000000001'::uuid;
            v_inv_yday := v_inv_yday + 5000.00;
        ELSIF i = 2 THEN
            EXECUTE format(
                'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, ''CREDIT_CARD'', 4000.00, ''DEMO-TXN-STAY-0002'', ($2::timestamp + interval ''14 hours'') AT TIME ZONE ''Asia/Kolkata'', $3)',
                s
            ) USING v_bid, v_yday, '40000000-0000-4000-8000-000000000002'::uuid;
            v_inv_yday := v_inv_yday + 4000.00;
        ELSIF i = 3 THEN
            v_tot := v_rtotal + round(v_rtotal * 0.12, 2);
            EXECUTE format(
                'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, ''NET_BANKING'', $2, ''DEMO-TXN-STAY-0003'', ($3::timestamp + interval ''15 hours'') AT TIME ZONE ''Asia/Kolkata'', $4)',
                s
            ) USING v_bid, v_tot, v_yday, '40000000-0000-4000-8000-000000000003'::uuid;
            v_inv_yday := v_inv_yday + v_tot;
        ELSIF i = 5 THEN
            EXECUTE format(
                'INSERT INTO %I.ga_charges(booking_id, service_id, description, category, quantity, unit_price, tax_pct, request_id, actor_id) VALUES ($1, 3, $2, ''Wellness'', 1, 3200.00, 18.00, $3, 1)',
                s
            ) USING v_bid, v_svcs[3][1], '30000000-0000-4000-8000-000000000005'::uuid;
            EXECUTE format(
                'INSERT INTO %I.payments(booking_id, payment_method, amount, transaction_id, payment_date, request_id) VALUES ($1, ''CASH'', 15000.00, ''DEMO-TXN-STAY-0005'', ($2::timestamp + interval ''18 hours'') AT TIME ZONE ''Asia/Kolkata'', $3)',
                s
            ) USING v_bid, v_yday, '40000000-0000-4000-8000-000000000005'::uuid;
            v_inv_yday := v_inv_yday + 15000.00;
        END IF;
    END LOOP;

    -- 12 Upcoming CONFIRMED reservations (first 3 arriving today, remaining 9 over next 6 days)
    FOR i IN 1..array_length(v_confirmed, 1) LOOP
        v_cid := v_confirmed[i][1];
        v_rid := v_confirmed[i][2];
        v_ci := v_today + v_confirmed[i][3];
        v_co := v_today + v_confirmed[i][4];
        v_nights := v_co - v_ci;
        v_rate := v_rooms[v_rid][4]::numeric;
        v_rtotal := round(v_rate * v_nights, 2);

        EXECUTE format(
            'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, $5, $6, $7, ''CONFIRMED'', ''PENDING'', true)',
            s
        ) USING v_cid, v_rid, v_ci, v_co, v_confirmed[i][5], v_rate, v_rtotal;
    END LOOP;

    -- 3 Historical / Cancelled reservations (total = 30 bookings)
    FOR i IN 1..array_length(v_cancelled, 1) LOOP
        v_cid := v_cancelled[i][1];
        v_rid := v_cancelled[i][2];
        v_ci := v_today + v_cancelled[i][3];
        v_co := v_today + v_cancelled[i][4];
        v_nights := v_co - v_ci;
        v_rate := v_rooms[v_rid][4]::numeric;
        v_rtotal := round(v_rate * v_nights, 2);

        EXECUTE format(
            'INSERT INTO %I.bookings(customer_id, room_id, check_in, check_out, guest_count, nightly_rate, total_amount, booking_status, payment_status, billing_required) VALUES ($1, $2, $3, $4, $5, $6, $7, ''CANCELLED'', ''PENDING'', true)',
            s
        ) USING v_cid, v_rid, v_ci, v_co, v_cancelled[i][5], v_rate, v_rtotal;
    END LOOP;

    -- Inventory items and stock history
    EXECUTE format($q$
        INSERT INTO %I.ga_inventory(sku, name, category, unit, stock, reorder_level) VALUES
            ('SKU-LINEN-01', 'Egyptian Cotton Bath Towels', 'Housekeeping', 'sets', 64, 20),
            ('SKU-ROBE-02', 'Plush Spa Bathrobes', 'Housekeeping', 'pieces', 12, 15),
            ('SKU-AMEN-03', 'Botanical Bath Amenity Kit', 'Guest Supplies', 'kits', 140, 40),
            ('SKU-RFID-04', 'Contactless RFID Keycards', 'Front Desk', 'cards', 0, 50),
            ('SKU-WATR-05', 'Glass Mineral Water 750ml', 'F&B', 'bottles', 88, 30),
            ('SKU-DETER-06', 'Eco Linen Concentrate', 'Laundry', 'litres', 24, 10)
    $q$, s);

    EXECUTE format($q$
        INSERT INTO %I.ga_stock_movements(item_id, delta, reason, request_id, actor_id) VALUES
            (1, 64, 'Initial demo housekeeping stock', '50000000-0000-4000-8000-000000000001'::uuid, 1),
            (2, 12, 'Initial spa robe allocation', '50000000-0000-4000-8000-000000000002'::uuid, 1),
            (3, 140, 'Initial guest amenity supply', '50000000-0000-4000-8000-000000000003'::uuid, 1),
            (5, 88, 'Minibar beverage restock', '50000000-0000-4000-8000-000000000005'::uuid, 1),
            (6, 24, 'Laundry supply replenishment', '50000000-0000-4000-8000-000000000006'::uuid, 1)
    $q$, s);

    -- Seasonal pricing rules
    EXECUTE format($q$
        INSERT INTO %I.ga_pricing_rules(room_type, start_date, end_date, min_rate, max_rate, adjustment, active) VALUES
            ('STANDARD', $1, $2, 2800.00, 4500.00, -5.00, true),
            ('DELUXE', $1, $2, 4200.00, 7200.00, 10.00, true),
            ('LUXURY_SUITE', $1, $2, 11500.00, 19500.00, 15.00, true)
    $q$, s) USING v_today, v_today + 30;

    -- Housekeeping, maintenance and guest-request tasks aligned to room statuses
    EXECUTE format($q$
        INSERT INTO %I.ga_tasks(kind, room_id, description, priority, status, assignee, created_by, completed_at) VALUES
            ('HOUSEKEEPING', 5, 'Checkout turnover sanitization for Room 105', 'HIGH', 'OPEN', 'Kavitha S.', 1, NULL),
            ('HOUSEKEEPING', 15, 'Deep suite refresh and linen change for Room 304', 'URGENT', 'IN_PROGRESS', 'Ramesh P.', 1, NULL),
            ('MAINTENANCE', 11, 'HVAC thermostat calibration in Room 206', 'HIGH', 'IN_PROGRESS', 'Suresh Eng.', 1, NULL),
            ('MAINTENANCE', 20, 'Balcony glass latch inspection in Suite 502', 'URGENT', 'OPEN', 'Vikram Maint.', 1, NULL),
            ('GUEST_REQUEST', 9, 'Extra feather pillows and evening chamomile tea for Room 204', 'NORMAL', 'OPEN', 'Front Desk', 1, NULL),
            ('GUEST_REQUEST', 18, 'Airport drop confirmation at 16:00 for Suite 403', 'HIGH', 'IN_PROGRESS', 'Concierge', 1, NULL),
            ('HOUSEKEEPING', 1, 'Pre-arrival room inspection for Room 101', 'NORMAL', 'COMPLETED', 'Kavitha S.', 1, clock_timestamp() - interval '2 hours'),
            ('HOUSEKEEPING', 12, 'Suite turndown readiness check for Room 301', 'NORMAL', 'COMPLETED', 'Ramesh P.', 1, clock_timestamp() - interval '1 hour')
    $q$, s);

    -- Yesterday daily closing snapshot (keeps today open for live billing/closing tests)
    EXECUTE format($q$
        INSERT INTO %I.ga_closings(business_date, collected, refunded, counted, invoice_total, notes, actor_id)
        VALUES ($1, $2, 0.00, $2, 0.00, 'Reconciled demo prior-day collections', 1)
    $q$, s) USING v_yday, v_inv_yday;

    -- Initial workspace-local audit events
    EXECUTE format($q$
        INSERT INTO %I.staff_audit(actor_id, action, target_kind, target_id) VALUES
            (1, 'WORKSPACE_PROVISIONED', 'WORKSPACE', 1),
            (1, 'HOTEL_SETTINGS_UPDATED', 'SETTINGS', 0),
            (1, 'TASK_CREATED', 'TASK', 1),
            (1, 'FINANCIAL_DAY_CLOSED', 'CLOSING', 1)
    $q$, s);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.seed_workspace_data(text) FROM PUBLIC;

-- Update provision_workspace cleanly with strict 100-booking limit and atomic sample provisioning.
CREATE OR REPLACE FUNCTION grandazure_demo.provision_workspace(p_id uuid) RETURNS void
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE
    s text := 'ga_dw_' || replace(p_id::text,'-','');
    w_role text;
    table_name text;
    row_limit integer;
    actor bigint;
BEGIN
    SELECT role INTO STRICT w_role FROM grandazure_demo.workspaces
        WHERE workspace_id=p_id AND expires_at>clock_timestamp() FOR UPDATE;
    EXECUTE format('CREATE SCHEMA %I',s);
    EXECUTE format('REVOKE ALL ON SCHEMA %I FROM PUBLIC',s);
    FOR table_name, row_limit IN SELECT * FROM (VALUES
        ('app_settings',100), ('staff_accounts',20), ('staff_audit',1000),
        ('customers',150), ('customer_accounts',150), ('rooms',60),
        ('bookings',100), ('payments',300), ('ga_folios',150),
        ('ga_charges',500), ('ga_refunds',300), ('ga_invoices',150),
        ('ga_service_catalog',100), ('ga_inventory',100), ('ga_stock_movements',500),
        ('ga_tasks',300), ('ga_pricing_rules',100), ('ga_closings',100)
    ) AS limits(relname, maximum_rows)
    LOOP
        EXECUTE format('CREATE TABLE %I.%I (LIKE public.%I INCLUDING ALL)',s,table_name,table_name);
        EXECUTE format('REVOKE ALL ON TABLE %I.%I FROM PUBLIC',s,table_name);
        EXECUTE format('CREATE TRIGGER demo_row_limit BEFORE INSERT ON %I.%I FOR EACH ROW EXECUTE FUNCTION grandazure_demo.limit_rows(%L)',s,table_name,row_limit);
    END LOOP;
    EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA %I FROM PUBLIC',s);
    EXECUTE format('ALTER TABLE %I.bookings ADD FOREIGN KEY(customer_id) REFERENCES %I.customers(customer_id) ON DELETE RESTRICT, ADD FOREIGN KEY(room_id) REFERENCES %I.rooms(room_id) ON DELETE RESTRICT',s,s,s);
    EXECUTE format('ALTER TABLE %I.payments ADD FOREIGN KEY(booking_id) REFERENCES %I.bookings(booking_id) ON DELETE RESTRICT',s,s);
    EXECUTE format('ALTER TABLE %I.customer_accounts ADD FOREIGN KEY(customer_id) REFERENCES %I.customers(customer_id) ON DELETE RESTRICT',s,s);
    EXECUTE format('ALTER TABLE %I.ga_folios ADD FOREIGN KEY(booking_id) REFERENCES %I.bookings(booking_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_charges ADD FOREIGN KEY(booking_id) REFERENCES %I.ga_folios(booking_id), ADD FOREIGN KEY(service_id) REFERENCES %I.ga_service_catalog(id)',s,s,s);
    EXECUTE format('ALTER TABLE %I.ga_refunds ADD FOREIGN KEY(payment_id) REFERENCES %I.payments(payment_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_invoices ADD FOREIGN KEY(booking_id) REFERENCES %I.ga_folios(booking_id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_stock_movements ADD FOREIGN KEY(item_id) REFERENCES %I.ga_inventory(id)',s,s);
    EXECUTE format('ALTER TABLE %I.ga_tasks ADD FOREIGN KEY(room_id) REFERENCES %I.rooms(room_id)',s,s);
    EXECUTE format('INSERT INTO %I.staff_accounts(username,full_name,password_hash,role) VALUES ($1,$2,$3,$4) RETURNING staff_id',s)
        INTO actor USING 'demo-actor', CASE WHEN w_role='ADMIN' THEN 'Demo Administrator' ELSE 'Demo Staff' END, '!DEMO_LOGIN_DISABLED!', w_role;
    IF actor<>1 THEN RAISE EXCEPTION 'Unexpected demo actor identity'; END IF;
    PERFORM grandazure_demo.seed_workspace_data(s);
    INSERT INTO grandazure_demo.provisioned(workspace_id) VALUES(p_id);
END;
$$;
REVOKE ALL ON FUNCTION grandazure_demo.provision_workspace(uuid) FROM PUBLIC;

-- Tighten booking limit to 100 for any workspace already provisioned under V9 before V10 upgrade.
DO $$
DECLARE
    r RECORD;
    s text;
BEGIN
    FOR r IN SELECT workspace_id FROM grandazure_demo.provisioned LOOP
        s := 'ga_dw_' || replace(r.workspace_id::text, '-', '');
        IF to_regnamespace(s) IS NOT NULL THEN
            EXECUTE format('DROP TRIGGER IF EXISTS demo_row_limit ON %I.bookings', s);
            EXECUTE format('CREATE TRIGGER demo_row_limit BEFORE INSERT ON %I.bookings FOR EACH ROW EXECUTE FUNCTION grandazure_demo.limit_rows(''100'')', s);
        END IF;
    END LOOP;
END $$;
