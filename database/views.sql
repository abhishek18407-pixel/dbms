-- ============================================================================
-- Railway Reservation Management System - SQL Views
-- Demonstrates: INNER JOIN, LEFT JOIN, RIGHT JOIN, GROUP BY, HAVING,
--               Aggregate Functions, Subqueries, ORDER BY
-- ============================================================================

USE railway_reservation;

-- 1. View: Complete Booking Summary (INNER JOIN across 7 tables)
CREATE OR REPLACE VIEW vw_booking_details AS
SELECT
    b.booking_id,
    b.pnr,
    b.booking_date,
    b.total_fare,
    b.booking_status,
    u.user_id,
    u.name AS booked_by,
    u.email AS user_email,
    u.phone AS user_phone,
    s.schedule_id,
    s.journey_date,
    s.schedule_status,
    t.train_id,
    t.train_number,
    t.train_name,
    t.train_type,
    src.station_code AS source_code,
    src.station_name AS source_station,
    dst.station_code AS destination_code,
    dst.station_name AS destination_station,
    p.payment_method,
    p.payment_status,
    p.transaction_id,
    rfd.refund_transaction_id,
    rfd.refund_status,
    rfd.refund_amount
FROM bookings b
INNER JOIN users u ON b.user_id = u.user_id
INNER JOIN schedules s ON b.schedule_id = s.schedule_id
INNER JOIN trains t ON s.train_id = t.train_id
INNER JOIN stations src ON b.source_station_id = src.station_id
INNER JOIN stations dst ON b.destination_station_id = dst.station_id
LEFT JOIN payments p ON p.payment_id = (SELECT MAX(p2.payment_id) FROM payments p2 WHERE p2.booking_id = b.booking_id)
LEFT JOIN refunds rfd ON b.booking_id = rfd.booking_id;

-- 2. View: Seat Availability per Schedule and Coach Type (LEFT JOIN + GROUP BY)
CREATE OR REPLACE VIEW vw_schedule_seat_availability AS
SELECT
    sc.schedule_id,
    sc.journey_date,
    sc.schedule_status,
    t.train_id,
    t.train_number,
    t.train_name,
    c.coach_id,
    c.coach_number,
    c.coach_type,
    COUNT(st.seat_id) AS total_seats,
    COUNT(sr.reservation_id) AS booked_seats,
    (COUNT(st.seat_id) - COUNT(sr.reservation_id)) AS available_seats
FROM schedules sc
INNER JOIN trains t ON sc.train_id = t.train_id
INNER JOIN coaches c ON t.train_id = c.train_id
INNER JOIN seats st ON c.coach_id = st.coach_id
LEFT JOIN seat_reservations sr
    ON sr.schedule_id = sc.schedule_id
    AND sr.seat_id = st.seat_id
    AND sr.reservation_status = 'BOOKED'
GROUP BY
    sc.schedule_id, sc.journey_date, sc.schedule_status,
    t.train_id, t.train_number, t.train_name,
    c.coach_id, c.coach_number, c.coach_type;

-- 3. View: Train Revenue Summary (LEFT JOIN + Aggregate Functions + GROUP BY + HAVING)
CREATE OR REPLACE VIEW vw_train_revenue_report AS
SELECT
    t.train_id,
    t.train_number,
    t.train_name,
    t.train_type,
    COUNT(DISTINCT b.booking_id) AS total_bookings,
    SUM(CASE WHEN b.booking_status = 'CONFIRMED' THEN 1 ELSE 0 END) AS confirmed_bookings,
    SUM(CASE WHEN b.booking_status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled_bookings,
    COALESCE(SUM(CASE WHEN p.payment_status = 'SUCCESS' THEN p.amount ELSE 0 END), 0) AS gross_revenue,
    COALESCE(SUM(c.refund_amount), 0) AS total_refunds,
    (COALESCE(SUM(CASE WHEN p.payment_status = 'SUCCESS' THEN p.amount ELSE 0 END), 0)
     - COALESCE(SUM(c.refund_amount), 0)) AS net_revenue
FROM trains t
LEFT JOIN schedules s ON t.train_id = s.train_id
LEFT JOIN bookings b ON s.schedule_id = b.schedule_id
LEFT JOIN payments p ON b.booking_id = p.booking_id
LEFT JOIN cancellations c ON b.booking_id = c.booking_id
GROUP BY t.train_id, t.train_number, t.train_name, t.train_type
HAVING COUNT(DISTINCT b.booking_id) >= 0
ORDER BY net_revenue DESC;

-- 4. View: Station Utilization Overview (RIGHT JOIN demonstration)
-- Ensures all stations appear even if not yet assigned to any train route
CREATE OR REPLACE VIEW vw_station_traffic AS
SELECT
    st.station_id,
    st.station_code,
    st.station_name,
    st.city,
    st.state,
    COUNT(tr.route_id) AS total_train_stops
FROM train_routes tr
RIGHT JOIN stations st ON tr.station_id = st.station_id
GROUP BY st.station_id, st.station_code, st.station_name, st.city, st.state
ORDER BY total_train_stops DESC, st.station_name ASC;

-- 5. View: Passenger Ticket & Seat Details (INNER JOIN + Subquery for seat label)
CREATE OR REPLACE VIEW vw_passenger_tickets AS
SELECT
    b.pnr,
    b.booking_status,
    s.schedule_id,
    s.journey_date,
    t.train_number,
    t.train_name,
    ps.passenger_id,
    ps.passenger_name,
    ps.age,
    ps.gender,
    c.coach_number,
    c.coach_type,
    se.seat_number,
    se.seat_type,
    sr.reservation_status
FROM passengers ps
INNER JOIN bookings b ON ps.booking_id = b.booking_id
INNER JOIN schedules s ON b.schedule_id = s.schedule_id
INNER JOIN trains t ON s.train_id = t.train_id
LEFT JOIN seat_reservations sr ON ps.passenger_id = sr.passenger_id
LEFT JOIN seats se ON sr.seat_id = se.seat_id
LEFT JOIN coaches c ON se.coach_id = c.coach_id;
