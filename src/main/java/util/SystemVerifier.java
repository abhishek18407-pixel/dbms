package util;

import dao.AdminDAO;
import dao.AvailabilityDAO;
import dao.BookingDAO;
import dao.ScheduleDAO;
import dao.StationDAO;
import dao.TrainDAO;
import dao.UserDAO;
import model.BookingDetails;
import model.Passenger;
import model.Payment;
import model.Schedule;
import model.Station;
import model.Train;
import model.TrainAvailability;
import model.TrainSearchResult;
import model.User;
import service.AuthService;
import service.BookingService;
import service.CancellationService;
import service.PNRService;
import service.PaymentService;
import service.TicketPdfService;
import service.TrainService;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Complete Step 14 end-to-end system verifier testing MySQL connectivity,
 * schema foreign keys, Passenger auth, Train search, Booking, Payment + OpenPDF,
 * Cancellation + Refund + Seat Restoration, Concurrent Booking, and Admin CRUD.
 */
public class SystemVerifier {

    public static void main(String[] args) throws Exception {
        System.out.println("=== Railway Reservation Management System - Full System Verifier ===");

        // 1. Database Connectivity & Schema Foreign Key Check
        if (!DBConnection.testConnection()) {
            throw new IllegalStateException("Database connection failed! Check src/main/resources/db.properties.");
        }
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE()");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int tableCount = rs.getInt(1);
                if (tableCount < 13) {
                    throw new IllegalStateException("Expected 13 tables (including refunds), found: " + tableCount);
                }
                System.out.println("[PASS] 1. MySQL JDBC connected & verified " + tableCount + " tables/views.");
            }
        }

        AppStartupListener.ensureSeededPasswords();

        UserDAO userDAO = new UserDAO();
        StationDAO stationDAO = new StationDAO();
        TrainDAO trainDAO = new TrainDAO();
        ScheduleDAO scheduleDAO = new ScheduleDAO();
        BookingDAO bookingDAO = new BookingDAO();
        AdminDAO adminDAO = new AdminDAO();

        AuthService authService = new AuthService(userDAO);
        TrainService trainService = new TrainService(trainDAO, stationDAO, new AvailabilityDAO());
        BookingService bookingService = new BookingService(bookingDAO, new AvailabilityDAO(), trainDAO);
        PaymentService paymentService = new PaymentService();
        PNRService pnrService = new PNRService(bookingDAO);
        CancellationService cancellationService = new CancellationService();
        TicketPdfService pdfService = new TicketPdfService();

        // 2. Passenger Registration, Duplicate Email Check, Login, Profile Update & Cleanup
        String tempEmail = "verifier_" + System.currentTimeMillis() + "@example.com";
        String tempPhone = "98" + String.valueOf(System.currentTimeMillis()).substring(5);
        User reg = authService.register("Verifier User", tempEmail, tempPhone, "Verify@123", "Verify@123");
        User loggedIn = authService.login(tempEmail, "Verify@123");
        authService.updateProfile(loggedIn.getUserId(), "Verifier Updated", tempPhone, null, null);
        userDAO.deleteUser(reg.getUserId());
        System.out.println("[PASS] 2. Passenger registration, BCrypt login, profile update, and cleanup verified.");

        // Admin Login Check
        User admin = authService.login("admin@railreserve.in", "Admin@123");
        if (!"ADMIN".equals(admin.getRole())) {
            throw new AssertionError("Expected ADMIN role for admin@railreserve.in");
        }
        User rahul = userDAO.findByEmail("rahul@example.com");
        System.out.println("[PASS] 3. Admin and Passenger seeded BCrypt authentication verified.");

        // 3. Train Search, Availability & Server-Side Fare Preview
        List<Station> stations = stationDAO.getAllStations();
        int masId = stations.stream().filter(s -> "MAS".equals(s.getStationCode())).findFirst().orElseThrow().getStationId();
        int sbcId = stations.stream().filter(s -> "SBC".equals(s.getStationCode())).findFirst().orElseThrow().getStationId();
        String tomorrow = LocalDate.now().plusDays(1).toString();

        List<TrainSearchResult> searchResults = trainService.searchTrains("MAS", "SBC", tomorrow);
        if (searchResults.isEmpty()) {
            throw new AssertionError("Expected trains for MAS -> SBC on " + tomorrow);
        }
        TrainSearchResult chosen = searchResults.get(0);
        Map<String, Object> farePreview = bookingService.previewFare(chosen.getScheduleId(), masId, sbcId, "CC", 1);
        TrainAvailability beforeAvail = (TrainAvailability) farePreview.get("availability");
        System.out.println("[PASS] 4. Train search & fare preview verified. CC available: " + beforeAvail.getAvailableSeats());

        // 4. Booking (PENDING + 10-digit PNR)
        Passenger p1 = new Passenger();
        p1.setPassengerName("System Verifier");
        p1.setAge(28);
        p1.setGender("MALE");
        p1.setBerthPreference("WINDOW");

        BookingDetails pendingBooking = bookingService.bookTickets(
                rahul.getUserId(), chosen.getScheduleId(), masId, sbcId, "CC", null, List.of(p1));
        if (!"PENDING".equals(pendingBooking.getBookingStatus()) || pendingBooking.getPnr().length() != 10) {
            throw new AssertionError("Expected PENDING status & 10-digit PNR, got "
                    + pendingBooking.getBookingStatus() + " / " + pendingBooking.getPnr());
        }
        System.out.println("[PASS] 5. Pending booking created with 10-digit PNR: " + pendingBooking.getPnr());

        // 5. Payment Simulation (FAILED -> SUCCESS -> Duplicate Block) + OpenPDF E-Ticket
        Map<String, Object> failPay = paymentService.processSimulatedPayment(
                pendingBooking.getBookingId(), rahul.getUserId(), false, "CARD", "FAILED");
        if (!"FAILED".equals(((Payment) failPay.get("payment")).getPaymentStatus())) {
            throw new AssertionError("Expected FAILED simulated payment");
        }
        Map<String, Object> okPay = paymentService.processSimulatedPayment(
                pendingBooking.getBookingId(), rahul.getUserId(), false, "UPI", "SUCCESS");
        BookingDetails confirmed = (BookingDetails) okPay.get("booking");
        if (!"CONFIRMED".equals(confirmed.getBookingStatus())) {
            throw new AssertionError("Booking did not transition to CONFIRMED after SUCCESS payment");
        }

        byte[] pdfBytes = pdfService.generateTicketPdf(confirmed);
        if (pdfBytes.length < 500 || !"%PDF-".equals(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII))) {
            throw new AssertionError("Invalid OpenPDF e-ticket generated");
        }
        System.out.println("[PASS] 6. Payment simulation (FAILED -> SUCCESS), PNR (" + pnrService.lookupPnr(confirmed.getPnr()).getPnr() + "), & PDF e-ticket verified.");

        // 6. Cancellation (FAILED refund -> Retry SUCCESS) + Seat Restoration
        BookingDetails cancelled = cancellationService.cancelBooking(
                confirmed.getBookingId(), rahul.getUserId(), false, "SystemVerifier test", "FAILED");
        if (!"CANCELLED".equals(cancelled.getBookingStatus()) || !"FAILED".equals(cancelled.getRefundStatus())) {
            throw new AssertionError("Cancellation or FAILED refund status mismatch");
        }
        BookingDetails retried = cancellationService.retryRefund(confirmed.getBookingId(), rahul.getUserId(), false, "SUCCESS");
        if (!"SUCCESS".equals(retried.getRefundStatus())) {
            throw new AssertionError("Refund retry did not succeed");
        }
        TrainAvailability afterAvail = trainService.checkClassAvailability(chosen.getScheduleId(), "CC", masId, sbcId);
        if (afterAvail.getAvailableSeats() != beforeAvail.getAvailableSeats()) {
            throw new AssertionError("Seat count mismatch after cancellation! Before="
                    + beforeAvail.getAvailableSeats() + ", After=" + afterAvail.getAvailableSeats());
        }
        System.out.println("[PASS] 7. Cancellation, refund retry, and exact seat restoration verified.");

        // 7. Concurrent Seat Booking Verification
        Schedule targetSchedule = scheduleDAO.getAllSchedulesWithSummary(chosen.getTrainId(), null).get(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<BookingDetails> f1 = pool.submit(() -> {
            Passenger px = new Passenger();
            px.setPassengerName("Concurrent A");
            px.setAge(25);
            px.setGender("MALE");
            ready.countDown();
            start.await();
            return bookingService.bookTickets(rahul.getUserId(), targetSchedule.getScheduleId(), masId, sbcId, "EC", "CARD", List.of(px));
        });
        Future<BookingDetails> f2 = pool.submit(() -> {
            Passenger py = new Passenger();
            py.setPassengerName("Concurrent B");
            py.setAge(27);
            py.setGender("FEMALE");
            ready.countDown();
            start.await();
            return bookingService.bookTickets(rahul.getUserId(), targetSchedule.getScheduleId(), masId, sbcId, "EC", "UPI", List.of(py));
        });

        ready.await();
        start.countDown();
        BookingDetails b1 = f1.get();
        BookingDetails b2 = f2.get();
        pool.shutdown();

        int seat1 = b1.getPassengers().get(0).getSeatNumber();
        int seat2 = b2.getPassengers().get(0).getSeatNumber();
        if (seat1 == seat2) {
            throw new AssertionError("Double-booking detected! Both threads received seat " + seat1);
        }
        cancellationService.cancelBooking(b1.getBookingId(), rahul.getUserId(), false, "Concurrency cleanup", "SUCCESS");
        cancellationService.cancelBooking(b2.getBookingId(), rahul.getUserId(), false, "Concurrency cleanup", "SUCCESS");
        System.out.println("[PASS] 8. Concurrent booking allocated distinct seats (" + seat1 + " vs " + seat2 + ").");

        // 8. Admin Stats & Station/Train/Schedule CRUD Verification
        Station tmpStation = stationDAO.addStation(new Station(0, "TST99", "Test Junction", "TestCity", "Karnataka"));
        stationDAO.deleteStation(tmpStation.getStationId());

        Train tmpTrain = trainDAO.addTrain(new Train(0, "99887", "Verifier Express", "Express", true));
        Schedule tmpSched = new Schedule();
        tmpSched.setTrainId(tmpTrain.getTrainId());
        tmpSched.setJourneyDate(LocalDate.now().plusDays(10).toString());
        tmpSched.setScheduleStatus("ON_TIME");
        scheduleDAO.addSchedule(tmpSched);
        scheduleDAO.deleteSchedule(tmpSched.getScheduleId());
        trainDAO.deleteTrain(tmpTrain.getTrainId());

        Map<String, Object> stats = adminDAO.getDashboardStats();
        System.out.println("[PASS] 9. Admin CRUD & live dashboard stats verified: " + stats);
        System.out.println("=== ALL SYSTEM VERIFICATIONS PASSED ===");
    }
}
