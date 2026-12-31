-- PostgreSQL variant of data.sql, used only when spring.sql.init.platform=postgresql
-- (see application.yaml / the docker-compose environment). Postgres is a real,
-- persistent database - unlike the H2 in-memory DB used for local dev, this file
-- runs on every container start, so both the DDL and the seed inserts must be
-- idempotent (IF NOT EXISTS / ON CONFLICT DO NOTHING) or restarting the stack
-- would fail on the second run.

CREATE TABLE IF NOT EXISTS users (
    id INT GENERATED ALWAYS AS IDENTITY,
    first_name VARCHAR(255) NOT NULL,
    last_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) UNIQUE NOT NULL,
    phone VARCHAR(20),
    address VARCHAR(255),
    password VARCHAR(255),
    role VARCHAR(255) DEFAULT 'USER',
    auth_provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL',
    PRIMARY KEY (email)
);

CREATE TABLE IF NOT EXISTS orders (
    id INT GENERATED ALWAYS AS IDENTITY,
    user_email VARCHAR(255) NOT NULL,
    order_status VARCHAR(255) NOT NULL,
    order_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    ready_by TIMESTAMP,
    address_shipping VARCHAR(255) NOT NULL,
    total_price DECIMAL(10,2) NOT NULL,
    PRIMARY KEY (id),
    FOREIGN KEY (user_email) REFERENCES users (email)
);

-- CREATE TABLE IF NOT EXISTS above is a no-op against the orders table
-- that already exists in every deployed environment - this is what
-- actually adds the column there. Optional - set only when Keren advances
-- an order to IN_PROGRESS (see OrderService.advanceOrderStatus); must
-- never be overwritten by a later status change (READY/CANCELLED) once set.
ALTER TABLE orders ADD COLUMN IF NOT EXISTS ready_by TIMESTAMP;

-- ready_at/sent_at: the ACTUAL moment Keren advanced the order to READY/SENT
-- (server-side NOW(), not user-entered) - not to be confused with ready_by
-- above, which is an optional target date SHE types in while it's still
-- RECEIVED. Added 2026-09-10 alongside splitting the old combined
-- "מוכן / נשלח" status into two real ones (see Status.java) - Yaron wants
-- the real date each stage actually happened, not just the current status.
ALTER TABLE orders ADD COLUMN IF NOT EXISTS ready_at TIMESTAMP;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS sent_at TIMESTAMP;

-- Free-text remark the customer can attach when sending the order (see
-- OrderController.updateOrder). Optional; capped at 500 chars in the API.
ALTER TABLE orders ADD COLUMN IF NOT EXISTS note VARCHAR(500);

-- Discount coupons. An order remembers the coupon it used and the percent
-- that applied (a snapshot, so the order keeps its price if the coupon is
-- later edited). coupon_uses makes "once per customer" a database rule: the
-- UNIQUE key refuses a second use even if two requests arrive together. A
-- use row only exists for an order that was actually sent, and is removed if
-- that order is cancelled or deleted.
ALTER TABLE orders ADD COLUMN IF NOT EXISTS coupon_code VARCHAR(50);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS discount_percent INT;

CREATE TABLE IF NOT EXISTS coupons (
    code VARCHAR(50) PRIMARY KEY,
    percent INT NOT NULL,
    valid_until DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS coupon_uses (
    id INT GENERATED ALWAYS AS IDENTITY,
    code VARCHAR(50) NOT NULL,
    user_email VARCHAR(255) NOT NULL,
    order_id INT NOT NULL,
    used_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE (code, user_email)
);

-- Coupon admin page: fixed-amount coupons, a start date, several uses per
-- customer, an optional cap on total uses, and a note for Keren.
-- A coupon is a percent coupon (percent > 0, amount = 0) or a fixed-amount one (amount > 0, percent = 0).
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS amount DECIMAL(10,2) NOT NULL DEFAULT 0;
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS valid_from DATE;
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS max_uses_per_customer INT NOT NULL DEFAULT 1;
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS max_total_uses INT;
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS description VARCHAR(200);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS discount_amount DECIMAL(10,2);
-- One use per customer is now a per-coupon setting, enforced in the code.
ALTER TABLE coupon_uses DROP CONSTRAINT IF EXISTS coupon_uses_code_user_email_key;

-- Launch coupon: 10% off, valid through 31.12.2026 (Israel time), once per customer.
-- OPENWEB was the first launch code; it is switched off (not deleted) so the
-- coupon_uses history stays intact. OPENING10 replaces it.
INSERT INTO coupons (code, percent, valid_until) VALUES ('OPENING10', 10, DATE '2026-12-31')
ON CONFLICT (code) DO NOTHING;
UPDATE coupons SET active = FALSE WHERE code = 'OPENWEB';

-- Delivery. New tables only - the orders table is not changed: an order with
-- no row in order_delivery is a pickup, exactly as every order was before.
CREATE TABLE IF NOT EXISTS delivery_zones (
    id INT GENERATED ALWAYS AS IDENTITY,
    name VARCHAR(100) NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    min_order DECIMAL(10,2) NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS delivery_cities (
    city VARCHAR(100) PRIMARY KEY,
    zone_id INT NOT NULL,
    FOREIGN KEY (zone_id) REFERENCES delivery_zones (id)
);

-- One row per delivery order: where to, a note for the driver, and the fee
-- charged (kept here, so a later price change never alters a sent order).
CREATE TABLE IF NOT EXISTS order_delivery (
    order_id INT PRIMARY KEY,
    city VARCHAR(100) NOT NULL,
    address VARCHAR(255),
    note VARCHAR(300),
    fee DECIMAL(10,2) NOT NULL,
    FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
);

-- First-time seed only (a single statement, so a city Keren later removes does not come back on restart).
WITH z AS (
    INSERT INTO delivery_zones (name, price) SELECT 'יבנה והסביבה', 35 WHERE NOT EXISTS (SELECT 1 FROM delivery_zones) RETURNING id
)
INSERT INTO delivery_cities (city, zone_id)
SELECT c, z.id FROM z, unnest(ARRAY['כפר הנגיד','יבנה','גאליה','עיינות','בית עובד','בית חנן','נטעים','בית גמליאל','אירוס','נס ציונה']) AS c;

CREATE TABLE IF NOT EXISTS order_items (
    id INT GENERATED ALWAYS AS IDENTITY,
    order_id INT NOT NULL,
    product_id INT NOT NULL,
    quantity INT NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    PRIMARY KEY (id),
    FOREIGN KEY (order_id) REFERENCES orders (id)
);

-- What is inside a chocolate box line: a JSON array of {id, name, quantity}
-- (names are a snapshot, so the order still reads the same if a chocolate is
-- later renamed or deleted). NULL for every ordinary product line.
ALTER TABLE order_items ADD COLUMN IF NOT EXISTS composition TEXT;

-- Wrong-password counter per email (see LoginAttemptService): after 5 wrong
-- passwords the account is locked for 5 hours. Epoch milliseconds, so there
-- is no time-zone question.
CREATE TABLE IF NOT EXISTS login_attempts (
    email VARCHAR(255) PRIMARY KEY,
    failed_count INT NOT NULL DEFAULT 0,
    locked_until_ms BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS favorites (
    user_email VARCHAR(255) NOT NULL,
    item_id INT NOT NULL,
    PRIMARY KEY (user_email, item_id),
    FOREIGN KEY (user_email) REFERENCES users (email)
);

-- "Forgot password" reset links - see data.sql (H2 variant) for the full
-- explanation. token_hash is SHA-256 of the raw emailed token, never the
-- raw value; used_at makes a token single-use; a new request deletes any
-- prior unused row for that email rather than allowing more than one live
-- token per user.
CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id INT GENERATED ALWAYS AS IDENTITY,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_email VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (user_email) REFERENCES users (email)
);

-- No seed accounts here on purpose. This file runs on EVERY start of the
-- production database, and it used to insert test accounts (two of them
-- ADMIN) whose password hashes sit in this public repo - anyone could try to
-- crack them offline and log in as an admin. They were deleted from
-- production on 2026-12-14. For local development, register a user through
-- the site and set role = 'ADMIN' on it in your own local database.

-- Home page promotions strip (Keren's promotions page). All optional except the title.
CREATE TABLE IF NOT EXISTS promotions (
    id INT GENERATED ALWAYS AS IDENTITY,
    title VARCHAR(100) NOT NULL,
    text VARCHAR(500),
    image VARCHAR(500),
    delete_img_id VARCHAR(255),
    coupon_code VARCHAR(50),
    item_id INT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    valid_from DATE,
    valid_until DATE,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS background_color VARCHAR(20);
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS background_image VARCHAR(500);
ALTER TABLE promotions ADD COLUMN IF NOT EXISTS background_img_id VARCHAR(255);
