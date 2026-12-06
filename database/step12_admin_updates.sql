-- ============================================================================
-- Step 12 Non-Destructive Migration: Add state column to stations table
-- Compatible with MySQL 5.7 and MySQL 8.0 (avoids MariaDB-only IF NOT EXISTS)
-- ============================================================================

USE railway_reservation;

DELIMITER $$
DROP PROCEDURE IF EXISTS sp_add_station_state_col$$
CREATE PROCEDURE sp_add_station_state_col()
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = 'stations'
          AND COLUMN_NAME = 'state'
    ) THEN
        ALTER TABLE stations ADD COLUMN state VARCHAR(80) NOT NULL DEFAULT '' AFTER city;
    END IF;
END$$
DELIMITER ;

CALL sp_add_station_state_col();
DROP PROCEDURE sp_add_station_state_col;

UPDATE stations SET state = 'Karnataka' WHERE station_code IN ('SBC', 'MYS', 'YPR') AND state = '';
UPDATE stations SET state = 'Tamil Nadu' WHERE station_code IN ('MAS', 'KPD') AND state = '';
UPDATE stations SET state = 'Telangana' WHERE station_code IN ('HYB', 'SC') AND state = '';
UPDATE stations SET state = 'Maharashtra' WHERE station_code IN ('CSMT', 'MMCT', 'PUNE', 'NGP') AND state = '';
UPDATE stations SET state = 'Delhi' WHERE station_code = 'NDLS' AND state = '';
UPDATE stations SET state = 'Madhya Pradesh' WHERE station_code = 'BPL' AND state = '';
UPDATE stations SET state = 'West Bengal' WHERE station_code = 'HWH' AND state = '';
UPDATE stations SET state = 'Andhra Pradesh' WHERE station_code = 'BZA' AND state = '';
UPDATE stations SET state = 'Gujarat' WHERE station_code = 'ADI' AND state = '';
