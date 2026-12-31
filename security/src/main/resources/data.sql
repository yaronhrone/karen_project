
CREATE TABLE users (
    id INT AUTO_INCREMENT,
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
CREATE TABLE orders (
    id INT AUTO_INCREMENT ,
    user_email VARCHAR(255) NOT NULL,
    order_status VARCHAR(255) NOT NULL,
    order_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    -- Optional - set only when Keren advances an order to IN_PROGRESS (see
    -- OrderService.advanceOrderStatus). Nullable on purpose: most orders
    -- never get one, and it must never be overwritten by a later status
    -- change (READY/CANCELLED) once set.
    ready_by TIMESTAMP,
    -- Actual moment Keren advanced the order to READY/SENT (server-side
    -- NOW(), not user-entered) - see the postgres variant of this file for
    -- the full explanation of how these differ from ready_by above.
    ready_at TIMESTAMP,
    sent_at TIMESTAMP,
    -- Optional customer remark attached when the order is sent.
    note VARCHAR(500),
    -- Coupon the order used and the percent that applied (see the postgres variant).
    coupon_code VARCHAR(50),
    discount_percent INT,
    discount_amount DECIMAL(10,2),
    address_shipping VARCHAR(255) NOT NULL,
    total_price DECIMAL(10,2) NOT NULL,
    PRIMARY KEY (id),
    FOREIGN KEY (user_email) REFERENCES users (email)
    );

CREATE TABLE order_items (
    id INT AUTO_INCREMENT,
    order_id INT NOT NULL,
    product_id INT NOT NULL,
    quantity INT NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    composition VARCHAR(2000),
    PRIMARY KEY (id),
    FOREIGN KEY (order_id) REFERENCES orders (id)
);
CREATE TABLE coupons (
    code VARCHAR(50) PRIMARY KEY,
    percent INT NOT NULL,
    valid_until DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    amount DECIMAL(10,2) NOT NULL DEFAULT 0,
    valid_from DATE,
    max_uses_per_customer INT NOT NULL DEFAULT 1,
    max_total_uses INT,
    description VARCHAR(200)
);
CREATE TABLE coupon_uses (
    id INT AUTO_INCREMENT,
    code VARCHAR(50) NOT NULL,
    user_email VARCHAR(255) NOT NULL,
    order_id INT NOT NULL,
    used_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
INSERT INTO coupons (code, percent, valid_until) VALUES ('OPENING10', 10, DATE '2026-12-31');
CREATE TABLE delivery_zones (
    id INT AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    price DECIMAL(10,2) NOT NULL,
    min_order DECIMAL(10,2) NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id)
);
CREATE TABLE delivery_cities (
    city VARCHAR(100) PRIMARY KEY,
    zone_id INT NOT NULL,
    FOREIGN KEY (zone_id) REFERENCES delivery_zones (id)
);
CREATE TABLE order_delivery (
    order_id INT PRIMARY KEY,
    city VARCHAR(100) NOT NULL,
    address VARCHAR(255),
    note VARCHAR(300),
    fee DECIMAL(10,2) NOT NULL,
    FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE
);
INSERT INTO delivery_zones (name, price) VALUES ('יבנה והסביבה', 35);
INSERT INTO delivery_cities (city, zone_id) SELECT c, id FROM delivery_zones, (VALUES ('כפר הנגיד'),('יבנה'),('גאליה'),('עיינות'),('בית עובד'),('בית חנן'),('נטעים'),('בית גמליאל'),('אירוס'),('נס ציונה')) AS t(c);
CREATE TABLE login_attempts (
    email VARCHAR(255) PRIMARY KEY,
    failed_count INT NOT NULL DEFAULT 0,
    locked_until_ms BIGINT NOT NULL DEFAULT 0
);
CREATE TABLE favorites (
    user_email VARCHAR(255) NOT NULL,
    item_id INT NOT NULL,
    PRIMARY KEY (user_email, item_id),
    FOREIGN KEY (user_email) REFERENCES users (email)
    );

-- "Forgot password" reset links. token_hash is SHA-256 of the raw token
-- emailed to the user - never store the raw token at rest. used_at makes a
-- token single-use; expires_at bounds how long a link stays valid. A new
-- request deletes any prior unused row for that email (see
-- PasswordResetTokenRepository.deleteAllForEmail) rather than allowing more
-- than one live token per user.
CREATE TABLE password_reset_tokens (
    id INT AUTO_INCREMENT,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    user_email VARCHAR(255) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    FOREIGN KEY (user_email) REFERENCES users (email)
);


-- Local dev/test seed accounts only. Password hashes are kept unchanged so
-- existing local logins keep working; real names/emails/phones/addresses
-- that used to sit here were replaced with placeholders so they don't live
-- in source control. Passwords behind these hashes are only known to
-- whoever originally set them - swap in your own test data as needed, and
-- never seed real customer data here.
INSERT INTO users (first_name, last_name, email, phone, address, password, role, auth_provider) VALUES
('Test', 'User', 'user1@example.com', '0500000001', '1 Example St', '$2a$10$24P9JHWZJm8yRsJRpP4a.e11OvU9ynMvz6XAKJOrxl8Nhph7mojJ2', 'USER', 'LOCAL'),
('Test', 'Admin', 'admin1@example.com', '0500000002', '2 Example St', '$2a$10$K78Qy75RrDNQcAolPojuM.sI.otXpP23xhZYJ7p2fXrIMoI.k2ehO', 'ADMIN', 'LOCAL'),
('Test', 'Admin', 'admin2@example.com', '0500000003', '3 Example St', '$2a$10$bsK1s9DDupJJV0W6B.BrH.IitOJPFUsnyq.K2/iIH3sPL/lAkYvde', 'ADMIN', 'LOCAL');









CREATE TABLE promotions (
    id INT AUTO_INCREMENT,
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
    background_color VARCHAR(20),
    background_image VARCHAR(500),
    background_img_id VARCHAR(255),
    PRIMARY KEY (id)
);
