-- ============================================================================
-- Railway Reservation Management System - Database Triggers
-- Note: Critical seat allocation & locking remain in Java JDBC transactions;
--       triggers enforce audit consistency & domain invariants at DB layer.
-- ============================================================================

USE railway_reservation;

DELIMITER $$

-- 1. Trigger: Prevent double-booking or reserving a seat on a CANCELLED schedule
DROP TRIGGER IF EXISTS trg_before_seat_reservation_insert$$
CREATE TRIGGER trg_before_seat_reservation_insert
BEFORE INSERT ON seat_reservations
FOR EACH ROW
BEGIN
    DECLARE v_schedule_status VARCHAR(20);
    DECLARE v_existing_count INT DEFAULT 0;

    SELECT schedule_status INTO v_schedule_status
    FROM schedules
    WHERE schedule_id = NEW.schedule_id;

    IF v_schedule_status = 'CANCELLED' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Cannot reserve seat: Train schedule is cancelled.';
    END IF;

    IF NEW.reservation_status = 'BOOKED' THEN
        SELECT COUNT(*) INTO v_existing_count
        FROM seat_reservations
        WHERE schedule_id = NEW.schedule_id
          AND seat_id = NEW.seat_id
          AND reservation_status = 'BOOKED';

        IF v_existing_count > 0 THEN
            SIGNAL SQLSTATE '45000'
                SET MESSAGE_TEXT = 'Double-booking blocked: Seat is already booked for this schedule.';
        END IF;
    END IF;
END$$

-- 2. Trigger: Automatically release seat reservations if a booking is marked CANCELLED
DROP TRIGGER IF EXISTS trg_after_booking_cancel_update$$
CREATE TRIGGER trg_after_booking_cancel_update
AFTER UPDATE ON bookings
FOR EACH ROW
BEGIN
    IF OLD.booking_status <> 'CANCELLED' AND NEW.booking_status = 'CANCELLED' THEN
        UPDATE seat_reservations sr
        INNER JOIN passengers p ON sr.passenger_id = p.passenger_id
        SET sr.reservation_status = 'CANCELLED'
        WHERE p.booking_id = NEW.booking_id
          AND sr.reservation_status = 'BOOKED';
    END IF;
END$$

-- 3. Trigger: Validate train_routes arrival/departure logic before insert
DROP TRIGGER IF EXISTS trg_before_route_insert$$
CREATE TRIGGER trg_before_route_insert
BEFORE INSERT ON train_routes
FOR EACH ROW
BEGIN
    IF NEW.arrival_time IS NULL AND NEW.departure_time IS NULL THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'A route stop must specify at least arrival_time or departure_time.';
    END IF;
END$$

DELIMITER ;
