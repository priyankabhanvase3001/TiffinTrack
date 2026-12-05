-- =====================================================
-- TiffinTrack: Subscription-Based Tiffin Delivery Management System
-- Run this whole file once in MySQL Workbench (or: mysql -u root -p < tiffintrack.sql)
-- =====================================================

DROP DATABASE IF EXISTS tiffin_tracker;
CREATE DATABASE tiffin_tracker;
USE tiffin_tracker;

-- ---------- TABLES ----------

CREATE TABLE Vendor (
    vendor_id INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    contact VARCHAR(15) NOT NULL,
    address VARCHAR(150)
);

CREATE TABLE Customer (
    customer_id INT PRIMARY KEY AUTO_INCREMENT,
    vendor_id INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    contact VARCHAR(15) NOT NULL,
    address VARCHAR(150),
    FOREIGN KEY (vendor_id) REFERENCES Vendor(vendor_id) ON DELETE CASCADE
);

CREATE TABLE Plan (
    plan_id INT PRIMARY KEY AUTO_INCREMENT,
    plan_type VARCHAR(20) NOT NULL,           -- Weekly / Monthly
    price_per_meal DECIMAL(6,2) NOT NULL,
    meals_included INT NOT NULL
);

CREATE TABLE Subscription (
    sub_id INT PRIMARY KEY AUTO_INCREMENT,
    customer_id INT NOT NULL,
    plan_id INT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    status VARCHAR(20) DEFAULT 'Active',      -- Active / Expired / Cancelled
    total_due DECIMAL(8,2) DEFAULT 0,         -- maintained by trigger
    total_paid DECIMAL(8,2) DEFAULT 0,        -- maintained by trigger
    FOREIGN KEY (customer_id) REFERENCES Customer(customer_id) ON DELETE CASCADE,
    FOREIGN KEY (plan_id) REFERENCES Plan(plan_id)
);

CREATE TABLE DeliveryLog (
    log_id INT PRIMARY KEY AUTO_INCREMENT,
    sub_id INT NOT NULL,
    delivery_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL,              -- Delivered / Skipped / Holiday
    FOREIGN KEY (sub_id) REFERENCES Subscription(sub_id) ON DELETE CASCADE,
    UNIQUE (sub_id, delivery_date)
);

CREATE TABLE Payment (
    payment_id INT PRIMARY KEY AUTO_INCREMENT,
    sub_id INT NOT NULL,
    amount_paid DECIMAL(8,2) NOT NULL,
    payment_date DATE NOT NULL,
    mode VARCHAR(20),                         -- Cash / UPI / Card
    FOREIGN KEY (sub_id) REFERENCES Subscription(sub_id) ON DELETE CASCADE
);

-- ---------- TRIGGERS ----------

DELIMITER //

CREATE TRIGGER trg_update_due_after_delivery
AFTER INSERT ON DeliveryLog
FOR EACH ROW
BEGIN
    DECLARE meal_price DECIMAL(6,2);
    IF NEW.status = 'Delivered' THEN
        SELECT p.price_per_meal INTO meal_price
        FROM Subscription s
        JOIN Plan p ON s.plan_id = p.plan_id
        WHERE s.sub_id = NEW.sub_id;

        UPDATE Subscription
        SET total_due = total_due + meal_price
        WHERE sub_id = NEW.sub_id;
    END IF;
END //

CREATE TRIGGER trg_update_paid_after_payment
AFTER INSERT ON Payment
FOR EACH ROW
BEGIN
    UPDATE Subscription
    SET total_paid = total_paid + NEW.amount_paid
    WHERE sub_id = NEW.sub_id;
END //

DELIMITER ;

-- ---------- VIEWS ----------

CREATE VIEW pending_dues AS
SELECT c.customer_id, c.name, s.sub_id,
       s.total_due, s.total_paid,
       (s.total_due - s.total_paid) AS balance
FROM Customer c
JOIN Subscription s ON c.customer_id = s.customer_id
WHERE (s.total_due - s.total_paid) > 0;

CREATE VIEW frequent_skippers AS
SELECT s.sub_id, c.name, COUNT(*) AS skip_count
FROM DeliveryLog d
JOIN Subscription s ON d.sub_id = s.sub_id
JOIN Customer c ON s.customer_id = c.customer_id
WHERE d.status = 'Skipped'
  AND MONTH(d.delivery_date) = MONTH(CURRENT_DATE())
  AND YEAR(d.delivery_date) = YEAR(CURRENT_DATE())
GROUP BY s.sub_id, c.name
HAVING COUNT(*) >= 3;

CREATE VIEW monthly_revenue AS
SELECT v.vendor_id, v.name AS vendor_name,
       YEAR(p.payment_date) AS year,
       MONTH(p.payment_date) AS month,
       SUM(p.amount_paid) AS revenue
FROM Payment p
JOIN Subscription s ON p.sub_id = s.sub_id
JOIN Customer c ON s.customer_id = c.customer_id
JOIN Vendor v ON c.vendor_id = v.vendor_id
GROUP BY v.vendor_id, v.name, YEAR(p.payment_date), MONTH(p.payment_date);

-- ---------- SEED DATA (for testing and demo) ----------

INSERT INTO Vendor (name, contact, address) VALUES
('Annapurna Tiffin Service', '9876543210', 'Kothrud, Pune');

INSERT INTO Plan (plan_type, price_per_meal, meals_included) VALUES
('Monthly', 100.00, 30),
('Weekly', 110.00, 7);

INSERT INTO Customer (vendor_id, name, contact, address) VALUES
(1, 'Rahul Sharma', '9000000001', 'Karve Nagar, Pune'),
(1, 'Sneha Patil',  '9000000002', 'Warje, Pune'),
(1, 'Amit Kulkarni','9000000003', 'Kothrud, Pune'),
(1, 'Pooja Joshi',  '9000000004', 'Bavdhan, Pune'),
(1, 'Vikram More',  '9000000005', 'Aundh, Pune'),
(1, 'Neha Deshmukh','9000000006', 'Baner, Pune');

INSERT INTO Subscription (customer_id, plan_id, start_date, end_date, status) VALUES
(1, 1, '2026-10-01', '2026-10-30', 'Active'),
(2, 1, '2026-10-01', '2026-10-30', 'Active'),
(3, 2, '2026-10-05', '2026-10-11', 'Active'),
(4, 1, '2026-10-01', '2026-10-30', 'Active'),
(5, 2, '2026-10-05', '2026-10-11', 'Active');

-- These inserts fire the due trigger automatically
INSERT INTO DeliveryLog (sub_id, delivery_date, status) VALUES
(1, '2026-10-01', 'Delivered'),
(1, '2026-10-02', 'Delivered'),
(1, '2026-10-03', 'Skipped'),
(1, '2026-10-04', 'Skipped'),
(1, '2026-10-05', 'Skipped'),
(1, '2026-10-06', 'Delivered'),
(2, '2026-10-01', 'Delivered'),
(2, '2026-10-02', 'Delivered'),
(2, '2026-10-03', 'Delivered'),
(3, '2026-10-05', 'Delivered'),
(3, '2026-10-06', 'Holiday'),
(4, '2026-10-01', 'Delivered'),
(5, '2026-10-05', 'Delivered');

-- These inserts fire the paid trigger automatically
INSERT INTO Payment (sub_id, amount_paid, payment_date, mode) VALUES
(2, 300.00, '2026-10-04', 'UPI'),
(1, 100.00, '2026-10-06', 'Cash');

-- ---------- QUICK CHECKS (run these to confirm everything works) ----------
-- SELECT * FROM Subscription;       -- total_due / total_paid should be filled
-- SELECT * FROM pending_dues;       -- Rahul, Amit, Pooja, Vikram should appear
-- SELECT * FROM frequent_skippers;  -- Rahul (3 skips)
-- SELECT * FROM monthly_revenue;    -- 400 for October 2026
