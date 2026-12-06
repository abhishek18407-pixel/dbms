-- ============================================================================
-- Step 11 Non-Destructive Migration: Add refunds table to existing DB
-- Preserves all existing tables and records.
-- ============================================================================

USE railway_reservation;

CREATE TABLE IF NOT EXISTS refunds (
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

INSERT IGNORE INTO refunds (cancellation_id, booking_id, payment_id, refund_amount, cancellation_charge, refund_transaction_id, refund_status)
SELECT
    c.cancellation_id,
    c.booking_id,
    (SELECT MAX(p.payment_id) FROM payments p WHERE p.booking_id = c.booking_id AND p.payment_status IN ('SUCCESS', 'REFUNDED')),
    c.refund_amount,
    GREATEST(0, COALESCE((SELECT p2.amount FROM payments p2 WHERE p2.booking_id = c.booking_id AND p2.payment_status IN ('SUCCESS', 'REFUNDED') ORDER BY p2.payment_id DESC LIMIT 1), 0) - c.refund_amount),
    CONCAT('RFD-MIG-', c.cancellation_id, '-', c.booking_id),
    'SUCCESS'
FROM cancellations c
WHERE NOT EXISTS (SELECT 1 FROM refunds r WHERE r.cancellation_id = c.cancellation_id);
