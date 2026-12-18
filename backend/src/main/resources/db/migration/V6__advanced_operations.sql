-- Additive migration. No external credentials, data deletion or fabricated activity.
CREATE TABLE ga_service_catalog (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 name VARCHAR(120) NOT NULL UNIQUE, category VARCHAR(60) NOT NULL,
 price NUMERIC(12,2) NOT NULL CHECK(price>=0 AND price<>'NaN'),
 tax_pct NUMERIC(5,2) NOT NULL CHECK(tax_pct BETWEEN 0 AND 100), active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE ga_folios (
 booking_id BIGINT PRIMARY KEY REFERENCES bookings(booking_id),
 room_tax_pct NUMERIC(5,2) NOT NULL CHECK(room_tax_pct BETWEEN 0 AND 100),
 discount NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK(discount>=0 AND discount<>'NaN'),
 discount_reason VARCHAR(240), created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE ga_charges (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, booking_id BIGINT NOT NULL REFERENCES ga_folios(booking_id),
 service_id BIGINT NOT NULL REFERENCES ga_service_catalog(id), description VARCHAR(120) NOT NULL,
 category VARCHAR(60) NOT NULL, quantity INTEGER NOT NULL CHECK(quantity BETWEEN 1 AND 1000),
 unit_price NUMERIC(12,2) NOT NULL CHECK(unit_price>=0 AND unit_price<>'NaN'), tax_pct NUMERIC(5,2) NOT NULL CHECK(tax_pct BETWEEN 0 AND 100),
 request_id UUID NOT NULL UNIQUE, actor_id BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE ga_refunds (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, payment_id BIGINT NOT NULL REFERENCES payments(payment_id),
 amount NUMERIC(14,2) NOT NULL CHECK(amount>0 AND amount<>'NaN'), reason VARCHAR(240) NOT NULL,
 request_id UUID NOT NULL UNIQUE, actor_id BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE ga_invoices (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, booking_id BIGINT NOT NULL UNIQUE REFERENCES ga_folios(booking_id),
 issued_at TIMESTAMPTZ NOT NULL DEFAULT now(), snapshot TEXT NOT NULL,
 total NUMERIC(14,2) NOT NULL CHECK(total>=0 AND total<>'NaN'), actor_id BIGINT NOT NULL
);
CREATE TABLE ga_inventory (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, sku VARCHAR(40) NOT NULL UNIQUE, name VARCHAR(120) NOT NULL,
 category VARCHAR(60) NOT NULL, unit VARCHAR(30) NOT NULL, stock INTEGER NOT NULL DEFAULT 0 CHECK(stock>=0),
 reorder_level INTEGER NOT NULL CHECK(reorder_level>=0)
);
CREATE TABLE ga_stock_movements (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES ga_inventory(id),
 delta INTEGER NOT NULL CHECK(delta<>0), reason VARCHAR(240) NOT NULL, request_id UUID NOT NULL UNIQUE,
 actor_id BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE ga_tasks (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, kind VARCHAR(20) NOT NULL CHECK(kind IN ('HOUSEKEEPING','MAINTENANCE','GUEST_REQUEST')),
 room_id BIGINT NOT NULL REFERENCES rooms(room_id), description VARCHAR(240) NOT NULL,
 priority VARCHAR(10) NOT NULL CHECK(priority IN ('NORMAL','HIGH','URGENT')),
 status VARCHAR(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','IN_PROGRESS','COMPLETED')),
 assignee VARCHAR(120), created_by BIGINT NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now(), completed_at TIMESTAMPTZ
);
CREATE TABLE ga_pricing_rules (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, room_type VARCHAR(32) NOT NULL,
 start_date DATE NOT NULL, end_date DATE NOT NULL CHECK(end_date>=start_date),
 min_rate NUMERIC(12,2) NOT NULL CHECK(min_rate>0 AND min_rate<>'NaN'), max_rate NUMERIC(12,2) NOT NULL CHECK(max_rate>=min_rate AND max_rate<>'NaN'),
 adjustment NUMERIC(5,2) NOT NULL CHECK(adjustment BETWEEN -50 AND 100), active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE ga_closings (
 business_date DATE PRIMARY KEY, collected NUMERIC(14,2) NOT NULL, refunded NUMERIC(14,2) NOT NULL,
 counted NUMERIC(14,2) NOT NULL, invoice_total NUMERIC(14,2) NOT NULL, notes VARCHAR(240) NOT NULL,
 actor_id BIGINT NOT NULL, closed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ga_charges_booking ON ga_charges(booking_id);
CREATE INDEX ga_refunds_payment ON ga_refunds(payment_id);
CREATE INDEX ga_tasks_room ON ga_tasks(room_id,kind,status);
-- New stays require settlement. Existing stays remain compatible unless a folio is opened.
ALTER TABLE bookings ADD COLUMN billing_required BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE bookings ALTER COLUMN billing_required SET DEFAULT TRUE;
