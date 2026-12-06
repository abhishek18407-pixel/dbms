package dao;

import model.BookingDetails;
import model.Passenger;
import service.PNRService;
import util.DBConnection;
import util.FareCalculator;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public class BookingDAO {

    protected Connection openConnection() throws SQLException {
        return DBConnection.getConnection();
    }

    /**
     * Books tickets atomically inside a JDBC transaction:
     * 1. Locks the schedule row FOR UPDATE to serialize concurrent seat allocation.
     * 2. Verifies journey date, route stop order (srcStop < dstStop), and schedule/train status.
     * 3. Fetches available seats in the selected coach_type with FOR UPDATE and matches optional berth preference.
     * 4. Inserts booking, passengers, seat_reservations, and optional payment record.
     * 5. Commits or rolls back cleanly on any failure or double-booking conflict.
     */
    public BookingDetails createBookingTransaction(
            int userId,
            int scheduleId,
            int sourceStationId,
            int destStationId,
            String coachType,
            String paymentMethod,
            List<Passenger> passengers) throws SQLException {

        if (passengers == null || passengers.isEmpty()) {
            throw new IllegalArgumentException("At least one passenger is required.");
        }
        if (sourceStationId == destStationId) {
            throw new IllegalArgumentException("Source and destination stations must differ.");
        }

        Connection conn = null;
        try {
            conn = openConnection();
            conn.setAutoCommit(false);

            // 1. Lock schedule & check train active status
            String lockScheduleSql =
                    "SELECT sc.train_id, sc.journey_date, sc.schedule_status, t.train_type, t.active " +
                    "FROM schedules sc INNER JOIN trains t ON sc.train_id = t.train_id " +
                    "WHERE sc.schedule_id = ? FOR UPDATE";
            int trainId;
            LocalDate journeyDate;
            String trainType;
            String scheduleStatus;
            boolean trainActive;

            try (PreparedStatement ps = conn.prepareStatement(lockScheduleSql)) {
                ps.setInt(1, scheduleId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Selected schedule does not exist.");
                    }
                    trainId = rs.getInt("train_id");
                    journeyDate = rs.getDate("journey_date").toLocalDate();
                    trainType = rs.getString("train_type");
                    scheduleStatus = rs.getString("schedule_status");
                    trainActive = rs.getInt("active") == 1;
                }
            }

            if (!trainActive || "CANCELLED".equalsIgnoreCase(scheduleStatus) || "DEPARTED".equalsIgnoreCase(scheduleStatus)) {
                throw new IllegalStateException("This train schedule is not available for booking.");
            }
            if (journeyDate.isBefore(LocalDate.now())) {
                throw new IllegalStateException("Cannot book tickets for a past journey date.");
            }

            // 2. Validate route order
            String routeSql =
                    "SELECT r_src.stop_number AS src_stop, r_dst.stop_number AS dst_stop " +
                    "FROM train_routes r_src " +
                    "INNER JOIN train_routes r_dst ON r_src.train_id = r_dst.train_id " +
                    "WHERE r_src.train_id = ? AND r_src.station_id = ? AND r_dst.station_id = ?";
            int srcStop;
            int dstStop;
            try (PreparedStatement ps = conn.prepareStatement(routeSql)) {
                ps.setInt(1, trainId);
                ps.setInt(2, sourceStationId);
                ps.setInt(3, destStationId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Selected source or destination station is not on this train's route.");
                    }
                    srcStop = rs.getInt("src_stop");
                    dstStop = rs.getInt("dst_stop");
                    if (srcStop >= dstStop) {
                        throw new IllegalArgumentException("Destination station must come after source station.");
                    }
                }
            }

            // 3. Find and lock all available seats in requested coach class
            String availSeatsSql =
                    "SELECT s.seat_id, s.seat_type " +
                    "FROM seats s " +
                    "INNER JOIN coaches c ON s.coach_id = c.coach_id " +
                    "WHERE c.train_id = ? AND c.coach_type = ? " +
                    "  AND NOT EXISTS ( " +
                    "      SELECT 1 FROM seat_reservations sr " +
                    "      WHERE sr.schedule_id = ? AND sr.seat_id = s.seat_id AND sr.reservation_status = 'BOOKED' " +
                    "  ) " +
                    "ORDER BY c.coach_number ASC, s.seat_number ASC " +
                    "FOR UPDATE";

            List<Integer> availableSeatIds = new ArrayList<>();
            List<String> availableSeatTypes = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(availSeatsSql)) {
                ps.setInt(1, trainId);
                ps.setString(2, coachType.toUpperCase());
                ps.setInt(3, scheduleId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        availableSeatIds.add(rs.getInt("seat_id"));
                        availableSeatTypes.add(rs.getString("seat_type"));
                    }
                }
            }

            if (availableSeatIds.size() < passengers.size()) {
                throw new IllegalStateException("Insufficient seats available in " + coachType +
                        " (Requested: " + passengers.size() + ", Available: " + availableSeatIds.size() + ").");
            }

            // Match optional berth preferences first, then assign remaining available seats
            List<Integer> allocatedSeatIds = allocateSeatsByPreference(availableSeatIds, availableSeatTypes, passengers);
            if (new HashSet<>(allocatedSeatIds).size() != passengers.size()) {
                throw new IllegalStateException("Duplicate seat assignment blocked.");
            }

            // 4. Calculate authoritative server-side total fare (including charges) & generate unique PNR
            BigDecimal totalFare = FareCalculator.calculateBookingFareBreakdown(
                    coachType, trainType, srcStop, dstStop, passengers.size()).getTotalFare();
            String pnr = generateUniquePnr(conn);

            // 5. Insert booking (PENDING when payment is completed on payment.html; CONFIRMED if paid inline)
            boolean hasInlinePayment = paymentMethod != null && !paymentMethod.trim().isEmpty();
            String initialStatus = hasInlinePayment ? "CONFIRMED" : "PENDING";
            String insertBookingSql =
                    "INSERT INTO bookings (user_id, schedule_id, pnr, source_station_id, destination_station_id, total_fare, booking_status) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?)";
            int bookingId;
            try (PreparedStatement ps = conn.prepareStatement(insertBookingSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, userId);
                ps.setInt(2, scheduleId);
                ps.setString(3, pnr);
                ps.setInt(4, sourceStationId);
                ps.setInt(5, destStationId);
                ps.setBigDecimal(6, totalFare);
                ps.setString(7, initialStatus);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated booking_id.");
                    }
                    bookingId = keys.getInt(1);
                }
            }

            // 6. Insert passengers and seat_reservations
            String insertPassengerSql = "INSERT INTO passengers (booking_id, passenger_name, age, gender) VALUES (?, ?, ?, ?)";
            String insertReservationSql = "INSERT INTO seat_reservations (schedule_id, seat_id, passenger_id, reservation_status) VALUES (?, ?, ?, 'BOOKED')";

            for (int i = 0; i < passengers.size(); i++) {
                Passenger p = passengers.get(i);
                int passengerId;
                try (PreparedStatement psPass = conn.prepareStatement(insertPassengerSql, Statement.RETURN_GENERATED_KEYS)) {
                    psPass.setInt(1, bookingId);
                    psPass.setString(2, p.getPassengerName().trim());
                    psPass.setInt(3, p.getAge());
                    psPass.setString(4, p.getGender().trim().toUpperCase());
                    psPass.executeUpdate();
                    try (ResultSet keys = psPass.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Failed to retrieve generated passenger_id.");
                        }
                        passengerId = keys.getInt(1);
                    }
                }

                try (PreparedStatement psRes = conn.prepareStatement(insertReservationSql)) {
                    psRes.setInt(1, scheduleId);
                    psRes.setInt(2, allocatedSeatIds.get(i));
                    psRes.setInt(3, passengerId);
                    psRes.executeUpdate();
                }
            }

            // 7. Insert payment only when paymentMethod is provided (deferred to Payment step if omitted)
            if (paymentMethod != null && !paymentMethod.trim().isEmpty()) {
                String txnId = "TXN-" + paymentMethod.substring(0, Math.min(3, paymentMethod.length())).toUpperCase()
                        + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                String insertPaymentSql =
                        "INSERT INTO payments (booking_id, amount, payment_method, payment_status, transaction_id) " +
                        "VALUES (?, ?, ?, 'SUCCESS', ?)";
                try (PreparedStatement psPay = conn.prepareStatement(insertPaymentSql)) {
                    psPay.setInt(1, bookingId);
                    psPay.setBigDecimal(2, totalFare);
                    psPay.setString(3, paymentMethod.toUpperCase());
                    psPay.setString(4, txnId);
                    psPay.executeUpdate();
                }
            }

            conn.commit();
            return getBookingDetailsById(bookingId);
        } catch (SQLException | RuntimeException ex) {
            DBConnection.rollbackQuietly(conn);
            throw ex;
        } finally {
            DBConnection.resetAutoCommitQuietly(conn);
            if (conn != null) {
                conn.close();
            }
        }
    }

    private List<Integer> allocateSeatsByPreference(
            List<Integer> seatIds, List<String> seatTypes, List<Passenger> passengers) {
        boolean[] used = new boolean[seatIds.size()];
        Integer[] assigned = new Integer[passengers.size()];

        for (int pIdx = 0; pIdx < passengers.size(); pIdx++) {
            String pref = passengers.get(pIdx).getBerthPreference();
            if (pref == null || pref.isBlank() || "NO_PREF".equalsIgnoreCase(pref)) {
                continue;
            }
            for (int sIdx = 0; sIdx < seatIds.size(); sIdx++) {
                if (!used[sIdx] && pref.equalsIgnoreCase(seatTypes.get(sIdx))) {
                    used[sIdx] = true;
                    assigned[pIdx] = seatIds.get(sIdx);
                    break;
                }
            }
        }

        for (int pIdx = 0; pIdx < passengers.size(); pIdx++) {
            if (assigned[pIdx] != null) continue;
            for (int sIdx = 0; sIdx < seatIds.size(); sIdx++) {
                if (!used[sIdx]) {
                    used[sIdx] = true;
                    assigned[pIdx] = seatIds.get(sIdx);
                    break;
                }
            }
        }

        return List.of(assigned);
    }

    /**
     * Delegates transactional cancellation and seat restoration to CancellationDAO.
     */
    public BookingDetails cancelBookingTransaction(int bookingId, int requestingUserId, boolean isAdmin, String reason) throws SQLException {
        new CancellationDAO().cancelBookingTransaction(bookingId, requestingUserId, isAdmin, reason);
        return getBookingDetailsById(bookingId);
    }

    public BookingDetails getBookingDetailsByPnr(String pnr) throws SQLException {
        String sql = baseBookingQuery() + " WHERE b.pnr = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, pnr.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                BookingDetails details = mapBookingDetails(rs);
                attachPassengersAndClass(conn, details);
                return details;
            }
        }
    }

    public BookingDetails getBookingDetailsById(int bookingId) throws SQLException {
        String sql = baseBookingQuery() + " WHERE b.booking_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                BookingDetails details = mapBookingDetails(rs);
                attachPassengersAndClass(conn, details);
                return details;
            }
        }
    }

    public List<BookingDetails> getUserBookings(int userId, boolean upcomingOnly) throws SQLException {
        StringBuilder sql = new StringBuilder(baseBookingQuery());
        sql.append(" WHERE b.user_id = ? ");
        if (upcomingOnly) {
            sql.append(" AND s.journey_date >= CURDATE() AND b.booking_status = 'CONFIRMED' ");
        }
        sql.append(" ORDER BY b.booking_date DESC");

        return runBookingListQuery(sql.toString(), userId);
    }

    public List<BookingDetails> getCompletedOrCancelledBookings(int userId) throws SQLException {
        String sql = baseBookingQuery() +
                     " WHERE b.user_id = ? AND (s.journey_date < CURDATE() OR b.booking_status = 'CANCELLED') " +
                     " ORDER BY s.journey_date DESC, b.booking_date DESC";
        return runBookingListQuery(sql, userId);
    }

    private List<BookingDetails> runBookingListQuery(String sql, int userId) throws SQLException {
        List<BookingDetails> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BookingDetails d = mapBookingDetails(rs);
                    attachPassengersAndClass(conn, d);
                    list.add(d);
                }
            }
        }
        return list;
    }

    private void attachPassengersAndClass(Connection conn, BookingDetails details) throws SQLException {
        List<Passenger> pax = getPassengersForBooking(conn, details.getBookingId());
        details.setPassengers(pax);
        if (!pax.isEmpty() && pax.get(0).getCoachType() != null) {
            details.setTravelClass(pax.get(0).getCoachType());
        }
    }

    public List<BookingDetails> getAllBookings(String statusFilter, int page, int pageSize) throws SQLException {
        return getAllBookings(statusFilter, null, page, pageSize);
    }

    public List<BookingDetails> getAllBookings(String statusFilter, String searchQuery, int page, int pageSize) throws SQLException {
        StringBuilder sql = new StringBuilder(baseBookingQuery());
        sql.append(" WHERE 1=1 ");
        boolean hasFilter = statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter);
        boolean hasSearch = searchQuery != null && !searchQuery.trim().isEmpty();
        if (hasFilter) {
            sql.append(" AND b.booking_status = ? ");
        }
        if (hasSearch) {
            sql.append(" AND (UPPER(b.pnr) LIKE UPPER(?) OR LOWER(u.name) LIKE LOWER(?) OR t.train_number LIKE ? OR LOWER(t.train_name) LIKE LOWER(?)) ");
        }
        sql.append(" ORDER BY b.booking_date DESC LIMIT ? OFFSET ?");

        List<BookingDetails> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (hasFilter) {
                ps.setString(idx++, statusFilter.toUpperCase());
            }
            if (hasSearch) {
                String pattern = "%" + searchQuery.trim() + "%";
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
            }
            ps.setInt(idx++, pageSize);
            ps.setInt(idx, Math.max(0, (page - 1) * pageSize));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    BookingDetails d = mapBookingDetails(rs);
                    attachPassengersAndClass(conn, d);
                    list.add(d);
                }
            }
        }
        return list;
    }

    public int countBookings(String statusFilter) throws SQLException {
        return countBookings(statusFilter, null);
    }

    public int countBookings(String statusFilter, String searchQuery) throws SQLException {
        boolean hasFilter = statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter);
        boolean hasSearch = searchQuery != null && !searchQuery.trim().isEmpty();
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM bookings b " +
                "INNER JOIN users u ON b.user_id = u.user_id " +
                "INNER JOIN schedules s ON b.schedule_id = s.schedule_id " +
                "INNER JOIN trains t ON s.train_id = t.train_id WHERE 1=1 ");
        if (hasFilter) {
            sql.append(" AND b.booking_status = ? ");
        }
        if (hasSearch) {
            sql.append(" AND (UPPER(b.pnr) LIKE UPPER(?) OR LOWER(u.name) LIKE LOWER(?) OR t.train_number LIKE ? OR LOWER(t.train_name) LIKE LOWER(?)) ");
        }
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (hasFilter) {
                ps.setString(idx++, statusFilter.toUpperCase());
            }
            if (hasSearch) {
                String pattern = "%" + searchQuery.trim() + "%";
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx++, pattern);
                ps.setString(idx, pattern);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private List<Passenger> getPassengersForBooking(Connection conn, int bookingId) throws SQLException {
        String sql = "SELECT p.passenger_id, p.booking_id, p.passenger_name, p.age, p.gender, " +
                     "c.coach_number, c.coach_type, se.seat_number, se.seat_type, sr.reservation_status " +
                     "FROM passengers p " +
                     "LEFT JOIN seat_reservations sr ON p.passenger_id = sr.passenger_id " +
                     "LEFT JOIN seats se ON sr.seat_id = se.seat_id " +
                     "LEFT JOIN coaches c ON se.coach_id = c.coach_id " +
                     "WHERE p.booking_id = ? ORDER BY p.passenger_id ASC";
        List<Passenger> passengers = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Passenger p = new Passenger();
                    p.setPassengerId(rs.getInt("passenger_id"));
                    p.setBookingId(rs.getInt("booking_id"));
                    p.setPassengerName(rs.getString("passenger_name"));
                    p.setAge(rs.getInt("age"));
                    p.setGender(rs.getString("gender"));
                    p.setCoachNumber(rs.getString("coach_number"));
                    p.setCoachType(rs.getString("coach_type"));
                    int seatNum = rs.getInt("seat_number");
                    p.setSeatNumber(rs.wasNull() ? null : seatNum);
                    p.setSeatType(rs.getString("seat_type"));
                    p.setReservationStatus(rs.getString("reservation_status"));
                    passengers.add(p);
                }
            }
        }
        return passengers;
    }

    private String baseBookingQuery() {
        return "SELECT b.booking_id, b.user_id, u.name AS booked_by_name, u.email AS booked_by_email, " +
               "b.schedule_id, b.pnr, s.journey_date, s.schedule_status, " +
               "t.train_number, t.train_name, t.train_type, " +
               "src.station_code AS src_code, src.station_name AS src_name, " +
               "dst.station_code AS dst_code, dst.station_name AS dst_name, " +
               "r_src.departure_time, r_dst.arrival_time, " +
               "b.booking_date, b.total_fare, b.booking_status, " +
               "pay.payment_method, pay.payment_status, pay.transaction_id, " +
               "can.refund_amount, can.cancellation_reason, can.cancellation_date, " +
               "rfd.cancellation_charge, rfd.refund_transaction_id, rfd.refund_status, rfd.refund_date " +
               "FROM bookings b " +
               "INNER JOIN users u ON b.user_id = u.user_id " +
               "INNER JOIN schedules s ON b.schedule_id = s.schedule_id " +
               "INNER JOIN trains t ON s.train_id = t.train_id " +
               "INNER JOIN stations src ON b.source_station_id = src.station_id " +
               "INNER JOIN stations dst ON b.destination_station_id = dst.station_id " +
               "LEFT JOIN train_routes r_src ON t.train_id = r_src.train_id AND r_src.station_id = b.source_station_id " +
               "LEFT JOIN train_routes r_dst ON t.train_id = r_dst.train_id AND r_dst.station_id = b.destination_station_id " +
               "LEFT JOIN payments pay ON pay.payment_id = (SELECT MAX(p2.payment_id) FROM payments p2 WHERE p2.booking_id = b.booking_id) " +
               "LEFT JOIN cancellations can ON b.booking_id = can.booking_id " +
               "LEFT JOIN refunds rfd ON b.booking_id = rfd.booking_id";
    }

    private BookingDetails mapBookingDetails(ResultSet rs) throws SQLException {
        BookingDetails d = new BookingDetails();
        d.setBookingId(rs.getInt("booking_id"));
        d.setUserId(rs.getInt("user_id"));
        d.setBookedByName(rs.getString("booked_by_name"));
        d.setBookedByEmail(rs.getString("booked_by_email"));
        d.setScheduleId(rs.getInt("schedule_id"));
        d.setPnr(rs.getString("pnr"));
        d.setJourneyDate(rs.getDate("journey_date").toString());
        d.setScheduleStatus(rs.getString("schedule_status"));
        d.setTrainNumber(rs.getString("train_number"));
        d.setTrainName(rs.getString("train_name"));
        d.setTrainType(rs.getString("train_type"));
        d.setSourceCode(rs.getString("src_code"));
        d.setSourceStation(rs.getString("src_name"));
        d.setDestinationCode(rs.getString("dst_code"));
        d.setDestinationStation(rs.getString("dst_name"));
        Time dep = rs.getTime("departure_time");
        Time arr = rs.getTime("arrival_time");
        d.setDepartureTime(dep != null ? dep.toString().substring(0, 5) : "--:--");
        d.setArrivalTime(arr != null ? arr.toString().substring(0, 5) : "--:--");
        d.setBookingDate(rs.getTimestamp("booking_date"));
        d.setTotalFare(rs.getBigDecimal("total_fare"));
        d.setBookingStatus(rs.getString("booking_status"));
        d.setPaymentMethod(rs.getString("payment_method"));
        d.setPaymentStatus(rs.getString("payment_status"));
        d.setTransactionId(rs.getString("transaction_id"));
        d.setRefundAmount(rs.getBigDecimal("refund_amount"));
        d.setCancellationCharge(rs.getBigDecimal("cancellation_charge"));
        d.setRefundTransactionId(rs.getString("refund_transaction_id"));
        d.setRefundStatus(rs.getString("refund_status"));
        d.setRefundDate(rs.getTimestamp("refund_date"));
        d.setCancellationReason(rs.getString("cancellation_reason"));
        d.setCancellationDate(rs.getTimestamp("cancellation_date"));
        return d;
    }

    private String generateUniquePnr(Connection conn) throws SQLException {
        String checkSql = "SELECT COUNT(*) FROM bookings WHERE pnr = ?";
        for (int attempt = 0; attempt < 20; attempt++) {
            String pnr = PNRService.generateTenDigitCandidate();
            try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
                ps.setString(1, pnr);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        return pnr;
                    }
                }
            }
        }
        throw new SQLException("Unable to generate a unique 10-digit PNR after multiple attempts.");
    }
}
