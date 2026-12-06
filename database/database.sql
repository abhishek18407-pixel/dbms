-- ============================================================================
-- Railway Reservation Management System - Complete MySQL Database Schema
-- Engine: InnoDB | Normalization: 3NF | Character Set: utf8mb4
-- ============================================================================

DROP DATABASE IF EXISTS railway_reservation;
CREATE DATABASE railway_reservation
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE railway_reservation;

-- ============================================================================
-- 1. USERS TABLE
-- Candidate Keys: user_id (PK), email (UNIQUE), phone (UNIQUE)
-- ============================================================================
CREATE TABLE users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL,
    password VARCHAR(255) NOT NULL,
    phone VARCHAR(15) NOT NULL,
    role VARCHAR(10) NOT NULL DEFAULT 'USER',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_phone UNIQUE (phone),
    CONSTRAINT chk_users_role CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT chk_users_phone_len CHECK (CHAR_LENGTH(phone) >= 10)
) ENGINE=InnoDB;

CREATE INDEX idx_users_role ON users(role);

-- ============================================================================
-- 2. TRAINS TABLE
-- Candidate Keys: train_id (PK), train_number (UNIQUE)
-- ============================================================================
CREATE TABLE trains (
    train_id INT AUTO_INCREMENT PRIMARY KEY,
    train_number VARCHAR(10) NOT NULL,
    train_name VARCHAR(120) NOT NULL,
    train_type VARCHAR(30) NOT NULL,
    active TINYINT(1) NOT NULL DEFAULT 1,
    CONSTRAINT uk_trains_number UNIQUE (train_number),
    CONSTRAINT chk_trains_type CHECK (train_type IN ('Rajdhani', 'Shatabdi', 'Vande Bharat', 'Superfast', 'Express', 'Duronto', 'Mail')),
    CONSTRAINT chk_trains_active CHECK (active IN (0, 1))
) ENGINE=InnoDB;

CREATE INDEX idx_trains_active ON trains(active);
CREATE INDEX idx_trains_name ON trains(train_name);

-- ============================================================================
-- 3. STATIONS TABLE
-- Candidate Keys: station_id (PK), station_code (UNIQUE)
-- ============================================================================
CREATE TABLE stations (
    station_id INT AUTO_INCREMENT PRIMARY KEY,
    station_code VARCHAR(10) NOT NULL,
    station_name VARCHAR(120) NOT NULL,
    city VARCHAR(80) NOT NULL,
    state VARCHAR(80) NOT NULL DEFAULT '',
    CONSTRAINT uk_stations_code UNIQUE (station_code)
) ENGINE=InnoDB;

CREATE INDEX idx_stations_city ON stations(city);
CREATE INDEX idx_stations_name ON stations(station_name);

-- ============================================================================
-- 4. TRAIN_ROUTES TABLE
-- Ordered stops per train; enforces unique stop order and station per train
-- ============================================================================
CREATE TABLE train_routes (
    route_id INT AUTO_INCREMENT PRIMARY KEY,
    train_id INT NOT NULL,
    station_id INT NOT NULL,
    stop_number INT NOT NULL,
    arrival_time TIME NULL,
    departure_time TIME NULL,
    day_number INT NOT NULL DEFAULT 1,
    CONSTRAINT fk_routes_train FOREIGN KEY (train_id) REFERENCES trains(train_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_routes_station FOREIGN KEY (station_id) REFERENCES stations(station_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uk_route_train_stop UNIQUE (train_id, stop_number),
    CONSTRAINT uk_route_train_station UNIQUE (train_id, station_id),
    CONSTRAINT chk_routes_stop CHECK (stop_number >= 1),
    CONSTRAINT chk_routes_day CHECK (day_number >= 1)
) ENGINE=InnoDB;

CREATE INDEX idx_routes_station ON train_routes(station_id, train_id, stop_number);

-- ============================================================================
-- 5. SCHEDULES TABLE
-- Specific running date instances for each train
-- ============================================================================
CREATE TABLE schedules (
    schedule_id INT AUTO_INCREMENT PRIMARY KEY,
    train_id INT NOT NULL,
    journey_date DATE NOT NULL,
    schedule_status VARCHAR(20) NOT NULL DEFAULT 'ON_TIME',
    CONSTRAINT fk_schedules_train FOREIGN KEY (train_id) REFERENCES trains(train_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_schedule_train_date UNIQUE (train_id, journey_date),
    CONSTRAINT chk_schedule_status CHECK (schedule_status IN ('ON_TIME', 'DELAYED', 'CANCELLED', 'DEPARTED'))
) ENGINE=InnoDB;

CREATE INDEX idx_schedules_date ON schedules(journey_date, schedule_status);

-- ============================================================================
-- 6. COACHES TABLE
-- Coach configuration per train (SL, 3A, 2A, 1A, CC, EC)
-- ============================================================================
CREATE TABLE coaches (
    coach_id INT AUTO_INCREMENT PRIMARY KEY,
    train_id INT NOT NULL,
    coach_number VARCHAR(10) NOT NULL,
    coach_type VARCHAR(10) NOT NULL,
    total_seats INT NOT NULL,
    CONSTRAINT fk_coaches_train FOREIGN KEY (train_id) REFERENCES trains(train_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_coach_train_number UNIQUE (train_id, coach_number),
    CONSTRAINT chk_coaches_type CHECK (coach_type IN ('1A', '2A', '3A', 'SL', 'CC', 'EC')),
    CONSTRAINT chk_coaches_total_seats CHECK (total_seats > 0)
) ENGINE=InnoDB;

CREATE INDEX idx_coaches_train_type ON coaches(train_id, coach_type);

-- ============================================================================
-- 7. SEATS TABLE
-- Individual physical seats/berths inside each coach
-- ============================================================================
CREATE TABLE seats (
    seat_id INT AUTO_INCREMENT PRIMARY KEY,
    coach_id INT NOT NULL,
    seat_number INT NOT NULL,
    seat_type VARCHAR(20) NOT NULL,
    CONSTRAINT fk_seats_coach FOREIGN KEY (coach_id) REFERENCES coaches(coach_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_seat_coach_number UNIQUE (coach_id, seat_number),
    CONSTRAINT chk_seats_number CHECK (seat_number > 0),
    CONSTRAINT chk_seats_type CHECK (seat_type IN ('LOWER', 'MIDDLE', 'UPPER', 'SIDE_LOWER', 'SIDE_UPPER', 'WINDOW', 'AISLE', 'MIDDLE_CHAIR'))
) ENGINE=InnoDB;

CREATE INDEX idx_seats_coach ON seats(coach_id);

-- ============================================================================
-- 8. BOOKINGS TABLE
-- Candidate Keys: booking_id (PK), pnr (UNIQUE)
-- ============================================================================
CREATE TABLE bookings (
    booking_id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    schedule_id INT NOT NULL,
    pnr VARCHAR(12) NOT NULL,
    source_station_id INT NOT NULL,
    destination_station_id INT NOT NULL,
    booking_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total_fare DECIMAL(10, 2) NOT NULL,
    booking_status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED',
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_bookings_schedule FOREIGN KEY (schedule_id) REFERENCES schedules(schedule_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_bookings_source FOREIGN KEY (source_station_id) REFERENCES stations(station_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_bookings_dest FOREIGN KEY (destination_station_id) REFERENCES stations(station_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT uk_bookings_pnr UNIQUE (pnr),
    CONSTRAINT chk_bookings_stations CHECK (source_station_id <> destination_station_id),
    CONSTRAINT chk_bookings_fare CHECK (total_fare >= 0),
    CONSTRAINT chk_bookings_status CHECK (booking_status IN ('PENDING', 'CONFIRMED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_bookings_user ON bookings(user_id, booking_date);
CREATE INDEX idx_bookings_schedule ON bookings(schedule_id, booking_status);

-- ============================================================================
-- 9. PASSENGERS TABLE
-- Passengers associated with a booking
-- ============================================================================
CREATE TABLE passengers (
    passenger_id INT AUTO_INCREMENT PRIMARY KEY,
    booking_id INT NOT NULL,
    passenger_name VARCHAR(100) NOT NULL,
    age INT NOT NULL,
    gender VARCHAR(10) NOT NULL,
    CONSTRAINT fk_passengers_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT chk_passengers_age CHECK (age BETWEEN 1 AND 120),
    CONSTRAINT chk_passengers_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER'))
) ENGINE=InnoDB;

CREATE INDEX idx_passengers_booking ON passengers(booking_id);

-- ============================================================================
-- 10. PAYMENTS TABLE
-- Simulated payment transactions per booking
-- ============================================================================
CREATE TABLE payments (
    payment_id INT AUTO_INCREMENT PRIMARY KEY,
    booking_id INT NOT NULL,
    amount DECIMAL(10, 2) NOT NULL,
    payment_method VARCHAR(20) NOT NULL,
    payment_status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    transaction_id VARCHAR(50) NOT NULL,
    payment_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_payments_txn UNIQUE (transaction_id),
    CONSTRAINT chk_payments_amount CHECK (amount >= 0),
    CONSTRAINT chk_payments_method CHECK (payment_method IN ('UPI', 'CARD', 'NET_BANKING', 'CASH')),
    CONSTRAINT chk_payments_status CHECK (payment_status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'))
) ENGINE=InnoDB;

CREATE INDEX idx_payments_booking ON payments(booking_id);
CREATE INDEX idx_payments_status ON payments(payment_status);

-- ============================================================================
-- 11. CANCELLATIONS TABLE
-- Cancellation and refund audit history
-- ============================================================================
CREATE TABLE cancellations (
    cancellation_id INT AUTO_INCREMENT PRIMARY KEY,
    booking_id INT NOT NULL,
    cancellation_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    refund_amount DECIMAL(10, 2) NOT NULL,
    cancellation_reason VARCHAR(255) NOT NULL,
    CONSTRAINT fk_cancellations_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_cancellations_booking UNIQUE (booking_id),
    CONSTRAINT chk_cancellations_refund CHECK (refund_amount >= 0)
) ENGINE=InnoDB;

-- ============================================================================
-- 11B. REFUNDS TABLE
-- Tracks simulated refund processing, unique refund transaction ID, and status
-- ============================================================================
CREATE TABLE refunds (
    refund_id INT AUTO_INCREMENT PRIMARY KEY,
    cancellation_id INT NOT NULL,
    booking_id INT NOT NULL,
    payment_id INT NULL,
    refund_amount DECIMAL(10, 2) NOT NULL,
    cancellation_charge DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    refund_transaction_id VARCHAR(50) NOT NULL,
    refund_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    refund_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_refunds_cancellation FOREIGN KEY (cancellation_id) REFERENCES cancellations(cancellation_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_refunds_booking FOREIGN KEY (booking_id) REFERENCES bookings(booking_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_refunds_payment FOREIGN KEY (payment_id) REFERENCES payments(payment_id) ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT uk_refunds_booking UNIQUE (booking_id),
    CONSTRAINT uk_refunds_cancellation UNIQUE (cancellation_id),
    CONSTRAINT uk_refunds_txn UNIQUE (refund_transaction_id),
    CONSTRAINT chk_refunds_amount CHECK (refund_amount >= 0),
    CONSTRAINT chk_refunds_charge CHECK (cancellation_charge >= 0),
    CONSTRAINT chk_refunds_status CHECK (refund_status IN ('PENDING', 'SUCCESS', 'FAILED'))
) ENGINE=InnoDB;

CREATE INDEX idx_refunds_status ON refunds(refund_status);

-- ============================================================================
-- 12. SEAT_RESERVATIONS TABLE
-- Links a passenger to a physical seat on a schedule.
-- active_lock is a generated column (1 when BOOKED, NULL when CANCELLED) so
-- MySQL UNIQUE index strictly forbids double-booking while allowing cancelled
-- seats to be reserved again.
-- ============================================================================
CREATE TABLE seat_reservations (
    reservation_id INT AUTO_INCREMENT PRIMARY KEY,
    schedule_id INT NOT NULL,
    seat_id INT NOT NULL,
    passenger_id INT NOT NULL,
    reservation_status VARCHAR(20) NOT NULL DEFAULT 'BOOKED',
    active_lock TINYINT GENERATED ALWAYS AS (CASE WHEN reservation_status = 'BOOKED' THEN 1 ELSE NULL END) STORED,
    CONSTRAINT fk_res_schedule FOREIGN KEY (schedule_id) REFERENCES schedules(schedule_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_res_seat FOREIGN KEY (seat_id) REFERENCES seats(seat_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_res_passenger FOREIGN KEY (passenger_id) REFERENCES passengers(passenger_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT uk_active_seat_per_schedule UNIQUE (schedule_id, seat_id, active_lock),
    CONSTRAINT uk_res_passenger UNIQUE (passenger_id, schedule_id),
    CONSTRAINT chk_res_status CHECK (reservation_status IN ('BOOKED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_res_schedule_status ON seat_reservations(schedule_id, reservation_status);
CREATE INDEX idx_res_passenger ON seat_reservations(passenger_id);

-- ============================================================================
-- SAMPLE DATA INSERTION
-- ============================================================================

-- 1. Sample Users (BCrypt hashes: Admin@123 for admin, User@123 for passengers)
-- Verified BCrypt hashes generated with cost=10
INSERT INTO users (name, email, password, phone, role) VALUES
('System Administrator', 'admin@railreserve.in', '$2a$10$8K1p/a0dL1LXMw0v8pE4GuC.N/x0kI2i8E2S2N1H0H8jC2kH1vQ2K', '9800000001', 'ADMIN'),
('Rahul Sharma', 'rahul@example.com', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5L2F0x6L6R6M7bF9L3M2N8X1pY2W2', '9845011223', 'USER'),
('Priya Nair', 'priya@example.com', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5L2F0x6L6R6M7bF9L3M2N8X1pY2W2', '9845022334', 'USER'),
('Ananya Reddy', 'ananya@example.com', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5L2F0x6L6R6M7bF9L3M2N8X1pY2W2', '9845033445', 'USER'),
('Vikram Kulkarni', 'vikram@example.com', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5L2F0x6L6R6M7bF9L3M2N8X1pY2W2', '9845044556', 'USER');

-- 2. Sample Stations (16 major Indian Railway stations)
INSERT INTO stations (station_code, station_name, city, state) VALUES
('SBC', 'KSR Bengaluru City Junction', 'Bengaluru', 'Karnataka'),
('MYS', 'Mysuru Junction', 'Mysuru', 'Karnataka'),
('MAS', 'MGR Chennai Central', 'Chennai', 'Tamil Nadu'),
('KPD', 'Katpadi Junction', 'Vellore', 'Tamil Nadu'),
('HYB', 'Hyderabad Deccan', 'Hyderabad', 'Telangana'),
('SC', 'Secunderabad Junction', 'Hyderabad', 'Telangana'),
('CSMT', 'Chhatrapati Shivaji Maharaj Terminus', 'Mumbai', 'Maharashtra'),
('MMCT', 'Mumbai Central', 'Mumbai', 'Maharashtra'),
('PUNE', 'Pune Junction', 'Pune', 'Maharashtra'),
('NDLS', 'New Delhi', 'Delhi', 'Delhi'),
('BPL', 'Bhopal Junction', 'Bhopal', 'Madhya Pradesh'),
('NGP', 'Nagpur Junction', 'Nagpur', 'Maharashtra'),
('HWH', 'Howrah Junction', 'Kolkata', 'West Bengal'),
('BZA', 'Vijayawada Junction', 'Vijayawada', 'Andhra Pradesh'),
('ADI', 'Ahmedabad Junction', 'Ahmedabad', 'Gujarat'),
('YPR', 'Yesvantpur Junction', 'Bengaluru', 'Karnataka');

-- 3. Sample Trains (11 trains)
INSERT INTO trains (train_number, train_name, train_type, active) VALUES
('12007', 'Mysuru Shatabdi Express', 'Shatabdi', 1),
('12008', 'Chennai Shatabdi Express', 'Shatabdi', 1),
('20607', 'MGR Chennai - Mysuru Vande Bharat', 'Vande Bharat', 1),
('12627', 'Karnataka Express', 'Superfast', 1),
('12628', 'Karnataka Return Express', 'Superfast', 1),
('11302', 'Udyan Express', 'Express', 1),
('11301', 'Udyan Mumbai Express', 'Express', 1),
('12864', 'Bengaluru - Howrah Superfast', 'Superfast', 1),
('12951', 'Mumbai Rajdhani Express', 'Rajdhani', 1),
('12785', 'Kacheguda - Mysuru Express', 'Express', 1),
('12246', 'Yesvantpur - Howrah Duronto', 'Duronto', 1);

-- 4. Train Routes
-- Train 1 (12007): MAS -> KPD -> SBC -> MYS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(1, 3, 1, NULL, '06:00:00', 1),
(1, 4, 2, '07:40:00', '07:42:00', 1),
(1, 1, 3, '10:45:00', '10:50:00', 1),
(1, 2, 4, '13:00:00', NULL, 1);

-- Train 2 (12008): MYS -> SBC -> KPD -> MAS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(2, 2, 1, NULL, '14:15:00', 1),
(2, 1, 2, '16:15:00', '16:20:00', 1),
(2, 4, 3, '19:20:00', '19:22:00', 1),
(2, 3, 4, '21:25:00', NULL, 1);

-- Train 3 (20607): MAS -> KPD -> SBC -> MYS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(3, 3, 1, NULL, '05:50:00', 1),
(3, 4, 2, '07:15:00', '07:17:00', 1),
(3, 1, 3, '10:20:00', '10:25:00', 1),
(3, 2, 4, '12:20:00', NULL, 1);

-- Train 4 (12627): SBC -> YPR -> SC -> NGP -> BPL -> NDLS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(4, 1, 1, NULL, '19:20:00', 1),
(4, 16, 2, '19:32:00', '19:35:00', 1),
(4, 6, 3, '07:00:00', '07:10:00', 2),
(4, 12, 4, '15:30:00', '15:35:00', 2),
(4, 11, 5, '21:15:00', '21:20:00', 2),
(4, 10, 6, '09:00:00', NULL, 3);

-- Train 5 (12628): NDLS -> BPL -> NGP -> SC -> YPR -> SBC
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(5, 10, 1, NULL, '20:20:00', 1),
(5, 11, 2, '06:25:00', '06:30:00', 2),
(5, 12, 3, '12:30:00', '12:35:00', 2),
(5, 6, 4, '21:10:00', '21:20:00', 2),
(5, 16, 5, '09:30:00', '09:32:00', 3),
(5, 1, 6, '10:00:00', NULL, 3);

-- Train 6 (11302): SBC -> YPR -> PUNE -> CSMT
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(6, 1, 1, NULL, '20:40:00', 1),
(6, 16, 2, '20:52:00', '20:55:00', 1),
(6, 9, 3, '15:40:00', '15:45:00', 2),
(6, 7, 4, '19:55:00', NULL, 2);

-- Train 7 (11301): CSMT -> PUNE -> YPR -> SBC
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(7, 7, 1, NULL, '08:10:00', 1),
(7, 9, 2, '11:45:00', '11:50:00', 1),
(7, 16, 3, '05:30:00', '05:32:00', 2),
(7, 1, 4, '06:00:00', NULL, 2);

-- Train 8 (12864): SBC -> KPD -> BZA -> HWH
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(8, 1, 1, NULL, '10:35:00', 1),
(8, 4, 2, '13:45:00', '13:47:00', 1),
(8, 14, 3, '22:10:00', '22:20:00', 1),
(8, 13, 4, '18:55:00', NULL, 2);

-- Train 9 (12951): MMCT -> ADI -> BPL -> NDLS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(9, 8, 1, NULL, '17:00:00', 1),
(9, 15, 2, '23:10:00', '23:20:00', 1),
(9, 11, 3, '04:50:00', '04:55:00', 2),
(9, 10, 4, '08:32:00', NULL, 2);

-- Train 10 (12785): HYB -> SC -> SBC -> MYS
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(10, 5, 1, NULL, '19:05:00', 1),
(10, 6, 2, '19:25:00', '19:30:00', 1),
(10, 1, 3, '06:30:00', '06:40:00', 2),
(10, 2, 4, '09:40:00', NULL, 2);

-- Train 11 (12246): YPR -> BZA -> HWH
INSERT INTO train_routes (train_id, station_id, stop_number, arrival_time, departure_time, day_number) VALUES
(11, 16, 1, NULL, '11:00:00', 1),
(11, 14, 2, '21:40:00', '21:50:00', 1),
(11, 13, 3, '16:15:00', NULL, 2);

-- 5. Schedules (Past and upcoming dates dynamically anchored to CURDATE())
INSERT INTO schedules (train_id, journey_date, schedule_status) VALUES
(1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(1, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'ON_TIME'),
(2, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(2, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'ON_TIME'),
(3, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(3, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'ON_TIME'),
(4, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(4, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'ON_TIME'),
(5, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'ON_TIME'),
(6, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(6, DATE_ADD(CURDATE(), INTERVAL 4 DAY), 'ON_TIME'),
(7, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'ON_TIME'),
(8, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(9, DATE_ADD(CURDATE(), INTERVAL 2 DAY), 'ON_TIME'),
(10, DATE_ADD(CURDATE(), INTERVAL 1 DAY), 'ON_TIME'),
(11, DATE_ADD(CURDATE(), INTERVAL 3 DAY), 'ON_TIME'),
(4, DATE_SUB(CURDATE(), INTERVAL 4 DAY), 'DEPARTED');

-- 6. Coaches for all 11 trains
-- Shatabdi & Vande Bharat: CC, EC
INSERT INTO coaches (train_id, coach_number, coach_type, total_seats) VALUES
(1, 'C1', 'CC', 12), (1, 'E1', 'EC', 8),
(2, 'C1', 'CC', 12), (2, 'E1', 'EC', 8),
(3, 'C1', 'CC', 12), (3, 'E1', 'EC', 8),
-- Superfast / Express / Duronto: SL, 3A, 2A, 1A
(4, 'S1', 'SL', 12), (4, 'B1', '3A', 10), (4, 'A1', '2A', 8), (4, 'H1', '1A', 6),
(5, 'S1', 'SL', 12), (5, 'B1', '3A', 10), (5, 'A1', '2A', 8),
(6, 'S1', 'SL', 12), (6, 'B1', '3A', 10), (6, 'A1', '2A', 8),
(7, 'S1', 'SL', 12), (7, 'B1', '3A', 10), (7, 'A1', '2A', 8),
(8, 'S1', 'SL', 12), (8, 'B1', '3A', 10), (8, 'A1', '2A', 8),
-- Rajdhani: 3A, 2A, 1A
(9, 'B1', '3A', 10), (9, 'A1', '2A', 8), (9, 'H1', '1A', 6),
-- Kacheguda-Mysuru & Duronto
(10, 'S1', 'SL', 12), (10, 'B1', '3A', 10), (10, 'A1', '2A', 8),
(11, 'S1', 'SL', 12), (11, 'B1', '3A', 10), (11, 'A1', '2A', 8);

-- 7. Populate Seats automatically for every coach using a stored helper block / INSERT
DELIMITER $$
CREATE PROCEDURE sp_seed_seats()
BEGIN
    DECLARE done INT DEFAULT 0;
    DECLARE v_coach_id INT;
    DECLARE v_coach_type VARCHAR(10);
    DECLARE v_total_seats INT;
    DECLARE i INT;
    DECLARE v_seat_type VARCHAR(20);
    DECLARE cur CURSOR FOR SELECT coach_id, coach_type, total_seats FROM coaches;
    DECLARE CONTINUE HANDLER FOR NOT FOUND SET done = 1;

    OPEN cur;
    read_loop: LOOP
        FETCH cur INTO v_coach_id, v_coach_type, v_total_seats;
        IF done THEN
            LEAVE read_loop;
        END IF;
        SET i = 1;
        WHILE i <= v_total_seats DO
            IF v_coach_type IN ('CC', 'EC') THEN
                IF (i % 3) = 1 THEN SET v_seat_type = 'WINDOW';
                ELSEIF (i % 3) = 2 THEN SET v_seat_type = 'MIDDLE_CHAIR';
                ELSE SET v_seat_type = 'AISLE';
                END IF;
            ELSE
                IF (i % 8) = 1 OR (i % 8) = 4 THEN SET v_seat_type = 'LOWER';
                ELSEIF (i % 8) = 2 OR (i % 8) = 5 THEN SET v_seat_type = 'MIDDLE';
                ELSEIF (i % 8) = 3 OR (i % 8) = 6 THEN SET v_seat_type = 'UPPER';
                ELSEIF (i % 8) = 7 THEN SET v_seat_type = 'SIDE_LOWER';
                ELSE SET v_seat_type = 'SIDE_UPPER';
                END IF;
            END IF;
            INSERT INTO seats (coach_id, seat_number, seat_type) VALUES (v_coach_id, i, v_seat_type);
            SET i = i + 1;
        END WHILE;
    END LOOP;
    CLOSE cur;
END$$
DELIMITER ;

CALL sp_seed_seats();
DROP PROCEDURE sp_seed_seats;

-- 8. Sample Bookings (Confirmed + Cancelled + Completed)
INSERT INTO bookings (user_id, schedule_id, pnr, source_station_id, destination_station_id, total_fare, booking_status) VALUES
(2, 1, 'PNR8492014', 3, 1, 1500.00, 'CONFIRMED'),
(3, 7, 'PNR7361920', 1, 10, 4200.00, 'CONFIRMED'),
(4, 10, 'PNR6120458', 1, 7, 1850.00, 'CANCELLED'),
(2, 17, 'PNR5519082', 1, 6, 1600.00, 'CONFIRMED');

-- 9. Sample Passengers
INSERT INTO passengers (booking_id, passenger_name, age, gender) VALUES
(1, 'Rahul Sharma', 28, 'MALE'),
(1, 'Meera Sharma', 26, 'FEMALE'),
(2, 'Priya Nair', 31, 'FEMALE'),
(2, 'Karthik Nair', 34, 'MALE'),
(3, 'Ananya Reddy', 24, 'FEMALE'),
(4, 'Rahul Sharma', 28, 'MALE');

-- 10. Sample Payments
INSERT INTO payments (booking_id, amount, payment_method, payment_status, transaction_id) VALUES
(1, 1500.00, 'UPI', 'SUCCESS', 'TXN-UPI-20261201-001'),
(2, 4200.00, 'CARD', 'SUCCESS', 'TXN-CRD-20261201-002'),
(3, 1850.00, 'NET_BANKING', 'REFUNDED', 'TXN-NBK-20261201-003'),
(4, 1600.00, 'UPI', 'SUCCESS', 'TXN-UPI-20261125-004');

-- 11. Sample Cancellation & Refund
INSERT INTO cancellations (booking_id, refund_amount, cancellation_reason) VALUES
(3, 1480.00, 'Change in travel plans');

INSERT INTO refunds (cancellation_id, booking_id, payment_id, refund_amount, cancellation_charge, refund_transaction_id, refund_status) VALUES
(1, 3, 3, 1480.00, 370.00, 'RFD-20261201-003', 'SUCCESS');

-- 12. Sample Seat Reservations (Note: Booking 3 seat is CANCELLED so seat is released)
INSERT INTO seat_reservations (schedule_id, seat_id, passenger_id, reservation_status) VALUES
(1, (SELECT MIN(s.seat_id) FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 1 AND c.coach_type = 'CC'), 1, 'BOOKED'),
(1, (SELECT MIN(s.seat_id) + 1 FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 1 AND c.coach_type = 'CC'), 2, 'BOOKED'),
(7, (SELECT MIN(s.seat_id) FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 4 AND c.coach_type = '3A'), 3, 'BOOKED'),
(7, (SELECT MIN(s.seat_id) + 1 FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 4 AND c.coach_type = '3A'), 4, 'BOOKED'),
(10, (SELECT MIN(s.seat_id) FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 6 AND c.coach_type = '3A'), 5, 'CANCELLED'),
(17, (SELECT MIN(s.seat_id) FROM seats s JOIN coaches c ON s.coach_id = c.coach_id WHERE c.train_id = 4 AND c.coach_type = '3A'), 6, 'BOOKED');
