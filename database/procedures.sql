-- ============================================================================
-- Railway Reservation Management System - Stored Procedures
-- Demonstrates: Stored Procedures, Transactions, COMMIT, ROLLBACK,
--               Subqueries, Locking (FOR UPDATE), Exception Handlers
-- ============================================================================

USE railway_reservation;

DELIMITER $$

-- 1. Stored Procedure: Search Trains Between Two Stations on a Specific Date
DROP PROCEDURE IF EXISTS sp_search_trains$$
CREATE PROCEDURE sp_search_trains(
    IN p_source_station_id INT,
    IN p_dest_station_id INT,
    IN p_journey_date DATE
)
BEGIN
    SELECT
        sc.schedule_id,
        t.train_id,
        t.train_number,
        t.train_name,
        t.train_type,
        sc.journey_date,
        sc.schedule_status,
        r_src.stop_number AS src_stop,
        r_dst.stop_number AS dst_stop,
        r_src.departure_time,
        r_dst.arrival_time,
        r_src.day_number AS src_day,
        r_dst.day_number AS dst_day,
        TIMESTAMPDIFF(
            MINUTE,
            CONCAT(DATE_ADD(sc.journey_date, INTERVAL (r_src.day_number - 1) DAY), ' ', r_src.departure_time),
            CONCAT(DATE_ADD(sc.journey_date, INTERVAL (r_dst.day_number - 1) DAY), ' ', r_dst.arrival_time)
        ) AS duration_minutes,
        (
            SELECT COUNT(*)
            FROM seats st
            INNER JOIN coaches co ON st.coach_id = co.coach_id
            WHERE co.train_id = t.train_id
              AND NOT EXISTS (
                  SELECT 1 FROM seat_reservations sr
                  WHERE sr.schedule_id = sc.schedule_id
                    AND sr.seat_id = st.seat_id
                    AND sr.reservation_status = 'BOOKED'
              )
        ) AS total_available_seats
    FROM schedules sc
    INNER JOIN trains t ON sc.train_id = t.train_id
    INNER JOIN train_routes r_src ON t.train_id = r_src.train_id AND r_src.station_id = p_source_station_id
    INNER JOIN train_routes r_dst ON t.train_id = r_dst.train_id AND r_dst.station_id = p_dest_station_id
    WHERE t.active = 1
      AND sc.journey_date = p_journey_date
      AND sc.schedule_status <> 'CANCELLED'
      AND r_src.stop_number < r_dst.stop_number
    ORDER BY r_src.departure_time ASC;
END$$

-- 2. Stored Procedure: Atomic Ticket Cancellation with Refund & Seat Release
DROP PROCEDURE IF EXISTS sp_cancel_booking$$
CREATE PROCEDURE sp_cancel_booking(
    IN p_booking_id INT,
    IN p_user_id INT,
    IN p_is_admin TINYINT,
    IN p_reason VARCHAR(255),
    OUT p_refund_amount DECIMAL(10, 2),
    OUT p_status_message VARCHAR(150)
)
BEGIN
    DECLARE v_owner_id INT;
    DECLARE v_current_status VARCHAR(20);
    DECLARE v_total_fare DECIMAL(10, 2);
    DECLARE v_journey_date DATE;
    DECLARE v_hours_before INT;
    DECLARE v_refund_rate DECIMAL(4, 2);

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET p_refund_amount = 0.00;
        SET p_status_message = 'ERROR: Database transaction failed and rolled back.';
    END;

    START TRANSACTION;

    SELECT b.user_id, b.booking_status, b.total_fare, s.journey_date
    INTO v_owner_id, v_current_status, v_total_fare, v_journey_date
    FROM bookings b
    INNER JOIN schedules s ON b.schedule_id = s.schedule_id
    WHERE b.booking_id = p_booking_id
    FOR UPDATE;

    IF v_owner_id IS NULL THEN
        ROLLBACK;
        SET p_refund_amount = 0.00;
        SET p_status_message = 'ERROR: Booking not found.';
    ELSEIF p_is_admin = 0 AND v_owner_id <> p_user_id THEN
        ROLLBACK;
        SET p_refund_amount = 0.00;
        SET p_status_message = 'ERROR: Unauthorized cancellation attempt.';
    ELSEIF v_current_status = 'CANCELLED' THEN
        ROLLBACK;
        SET p_refund_amount = 0.00;
        SET p_status_message = 'ERROR: Booking is already cancelled.';
    ELSE
        SET v_hours_before = TIMESTAMPDIFF(HOUR, NOW(), CONCAT(v_journey_date, ' 06:00:00'));

        IF v_hours_before >= 48 THEN
            SET v_refund_rate = 0.90;
        ELSEIF v_hours_before >= 12 THEN
            SET v_refund_rate = 0.75;
        ELSEIF v_hours_before > 0 THEN
            SET v_refund_rate = 0.50;
        ELSE
            SET v_refund_rate = 0.00;
        END IF;

        SET p_refund_amount = ROUND(v_total_fare * v_refund_rate, 2);

        -- Release all seats linked to passengers of this booking
        UPDATE seat_reservations sr
        INNER JOIN passengers p ON sr.passenger_id = p.passenger_id
        SET sr.reservation_status = 'CANCELLED'
        WHERE p.booking_id = p_booking_id
          AND sr.reservation_status = 'BOOKED';

        -- Update booking status (preserve payment history)
        UPDATE bookings
        SET booking_status = 'CANCELLED'
        WHERE booking_id = p_booking_id;

        -- Record cancellation audit
        INSERT INTO cancellations (booking_id, refund_amount, cancellation_reason)
        VALUES (p_booking_id, p_refund_amount, COALESCE(NULLIF(p_reason, ''), 'Cancelled by user'));

        -- Record simulated refund entry
        INSERT INTO refunds (cancellation_id, booking_id, payment_id, refund_amount, cancellation_charge, refund_transaction_id, refund_status)
        VALUES (
            LAST_INSERT_ID(),
            p_booking_id,
            (SELECT MAX(payment_id) FROM payments WHERE booking_id = p_booking_id AND payment_status = 'SUCCESS'),
            p_refund_amount,
            GREATEST(0, v_total_fare - p_refund_amount),
            CONCAT('RFD-SP-', p_booking_id, '-', UNIX_TIMESTAMP()),
            'SUCCESS'
        );

        COMMIT;
        SET p_status_message = 'SUCCESS: Booking cancelled and seats released.';
    END IF;
END$$

-- 3. Stored Procedure: Admin High-Level Dashboard Summary
DROP PROCEDURE IF EXISTS sp_admin_dashboard_stats$$
CREATE PROCEDURE sp_admin_dashboard_stats()
BEGIN
    SELECT
        (SELECT COUNT(*) FROM users WHERE role = 'USER') AS total_users,
        (SELECT COUNT(*) FROM trains WHERE active = 1) AS active_trains,
        (SELECT COUNT(*) FROM trains) AS total_trains,
        (SELECT COUNT(*) FROM bookings) AS total_bookings,
        (SELECT COUNT(*) FROM bookings WHERE booking_status = 'CONFIRMED') AS confirmed_bookings,
        (SELECT COUNT(*) FROM bookings WHERE booking_status = 'CANCELLED') AS cancelled_bookings,
        (
            COALESCE((SELECT SUM(amount) FROM payments WHERE payment_status IN ('SUCCESS', 'REFUNDED')), 0)
            - COALESCE((SELECT SUM(refund_amount) FROM cancellations), 0)
        ) AS net_simulated_revenue;
END$$

DELIMITER ;
