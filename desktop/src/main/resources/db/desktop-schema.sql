-- Baseline SQLite schema from the original empty template; one statement per line.
-- Non-destructive: existing tables, rows and settings are not replaced.
CREATE TABLE IF NOT EXISTS admins (admin_id INTEGER PRIMARY KEY AUTOINCREMENT,username VARCHAR(50) NOT NULL UNIQUE,password_hash VARCHAR(128) NOT NULL,salt VARCHAR(64) NOT NULL,full_name VARCHAR(100) NOT NULL,security_answer_hash VARCHAR(128) NOT NULL,remember_token_hash VARCHAR(128) NULL,remember_token_expires DATETIME NULL,is_active TINYINT(1) NOT NULL DEFAULT 1,last_login DATETIME NULL,created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE TABLE IF NOT EXISTS rooms (room_id INTEGER PRIMARY KEY AUTOINCREMENT,room_number VARCHAR(10) NOT NULL UNIQUE,room_type VARCHAR(50) NOT NULL,floor INT NOT NULL,price DECIMAL(10,2) NOT NULL,capacity INT NOT NULL DEFAULT 2,status VARCHAR(50) NOT NULL DEFAULT 'Available',image_path VARCHAR(255) NULL,created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE INDEX IF NOT EXISTS idx_room_status ON rooms(status);
CREATE INDEX IF NOT EXISTS idx_room_type ON rooms(room_type);
CREATE TABLE IF NOT EXISTS customers (customer_id INTEGER PRIMARY KEY AUTOINCREMENT,full_name VARCHAR(120) NOT NULL,email VARCHAR(120) NOT NULL UNIQUE,phone VARCHAR(20) NOT NULL,address TEXT NULL,id_proof VARCHAR(80) NULL,created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP);
CREATE INDEX IF NOT EXISTS idx_customer_phone ON customers(phone);
CREATE INDEX IF NOT EXISTS idx_customer_name ON customers(full_name);
CREATE TABLE IF NOT EXISTS bookings (booking_id INTEGER PRIMARY KEY AUTOINCREMENT,customer_id INT NOT NULL,room_id INT NOT NULL,check_in DATE NOT NULL,check_out DATE NOT NULL,days INT NOT NULL,total_amount DECIMAL(12,2) NOT NULL DEFAULT 0,booking_status VARCHAR(50) NOT NULL DEFAULT 'Confirmed',payment_status VARCHAR(50) NOT NULL DEFAULT 'Pending',created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,CONSTRAINT fk_booking_customer FOREIGN KEY (customer_id) REFERENCES customers(customer_id) ON DELETE CASCADE,CONSTRAINT fk_booking_room FOREIGN KEY (room_id) REFERENCES rooms(room_id) ON DELETE CASCADE,CONSTRAINT chk_booking_dates CHECK (check_out > check_in));
CREATE INDEX IF NOT EXISTS idx_booking_dates ON bookings(room_id, check_in, check_out);
CREATE INDEX IF NOT EXISTS idx_booking_customer ON bookings(customer_id);
CREATE INDEX IF NOT EXISTS idx_booking_status ON bookings(booking_status);
CREATE INDEX IF NOT EXISTS idx_booking_created ON bookings(created_at);
CREATE TABLE IF NOT EXISTS payments (payment_id INTEGER PRIMARY KEY AUTOINCREMENT,booking_id INT NOT NULL,payment_method VARCHAR(50) NOT NULL,amount DECIMAL(12,2) NOT NULL,payment_date DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,transaction_id VARCHAR(64) NOT NULL UNIQUE,CONSTRAINT fk_payment_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE);
CREATE INDEX IF NOT EXISTS idx_payment_date ON payments(payment_date);
CREATE INDEX IF NOT EXISTS idx_payment_booking ON payments(booking_id);
CREATE TABLE IF NOT EXISTS app_settings (setting_key VARCHAR(50) PRIMARY KEY,setting_value VARCHAR(255) NOT NULL);
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('hotel_name', 'Grand Azure Hotel & Suites');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('currency', 'INR');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('tax_rate', '12');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('theme', 'light');
INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES ('vip_booking_threshold', '3');
