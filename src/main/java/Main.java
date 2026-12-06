import dao.BookingDAO;
import dao.PassengerDAO;
import dao.TrainDAO;
import dao.UserDAO;
import model.BookingDetails;
import model.Passenger;
import model.Train;
import model.User;
import util.DBConnection;
import util.PasswordUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Entry point for Step 2 verification: tests MySQL JDBC connectivity
 * and basic CRUD operations across UserDAO, TrainDAO, PassengerDAO, and BookingDAO.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("=== Railway Reservation System: Step 2 JDBC & DAO Test ===");

        // 1. Test MySQL JDBC Connection using credentials from db.properties
        try (Connection conn = DBConnection.getConnection()) {
            if (conn == null || conn.isClosed()) {
                System.err.println("[FAIL] Could not open MySQL connection.");
                return;
            }
            System.out.println("[OK] Connected to MySQL database: " + conn.getCatalog());
        } catch (SQLException ex) {
            System.err.println("[ERROR] MySQL connection failed: " + ex.getMessage());
            System.err.println("Verify MySQL is running and credentials in src/main/resources/db.properties are correct.");
            return;
        }

        UserDAO userDAO = new UserDAO();
        TrainDAO trainDAO = new TrainDAO();
        PassengerDAO passengerDAO = new PassengerDAO();
        BookingDAO bookingDAO = new BookingDAO();

        // 2. Basic Read & CRUD Test on UserDAO
        try {
            List<User> existingUsers = userDAO.getAllUsers();
            System.out.println("[OK] Found " + existingUsers.size() + " user(s) in database.");

            String tempEmail = "jdbc_test_" + System.currentTimeMillis() + "@example.com";
            User tempUser = new User();
            tempUser.setName("JDBC Test User");
            tempUser.setEmail(tempEmail);
            tempUser.setPhone("99" + String.valueOf(System.currentTimeMillis()).substring(5));
            tempUser.setPassword(PasswordUtil.hashPassword("Test@123"));
            tempUser.setRole("USER");

            User createdUser = userDAO.registerUser(tempUser);
            System.out.println("[OK] Created User ID: " + createdUser.getUserId());

            userDAO.updateProfile(createdUser.getUserId(), "JDBC Updated User", createdUser.getPhone());
            User fetchedUser = userDAO.findById(createdUser.getUserId());
            System.out.println("[OK] Updated User Name: " + fetchedUser.getName());

            userDAO.deleteUser(createdUser.getUserId());
            System.out.println("[OK] Deleted temporary test User.");
        } catch (SQLException ex) {
            System.err.println("[ERROR] UserDAO CRUD failed: " + ex.getMessage());
        }

        // 3. Basic CRUD Test on TrainDAO
        try {
            List<Train> trains = trainDAO.getAllTrains(false);
            System.out.println("[OK] Found " + trains.size() + " train(s) in database.");

            String testNum = String.valueOf(90000 + (int) (System.currentTimeMillis() % 9000));
            Train tempTrain = new Train(0, testNum, "JDBC Test Express", "Express", true);
            Train createdTrain = trainDAO.addTrain(tempTrain);
            System.out.println("[OK] Created Train ID: " + createdTrain.getTrainId() + " (" + createdTrain.getTrainNumber() + ")");

            createdTrain.setTrainName("JDBC Updated Express");
            trainDAO.updateTrain(createdTrain);
            Train fetchedTrain = trainDAO.getTrainById(createdTrain.getTrainId());
            System.out.println("[OK] Updated Train Name: " + fetchedTrain.getTrainName());

            trainDAO.deleteTrain(createdTrain.getTrainId());
            System.out.println("[OK] Deleted temporary test Train.");
        } catch (SQLException ex) {
            System.err.println("[ERROR] TrainDAO CRUD failed: " + ex.getMessage());
        }

        // 4. Basic Read & PassengerDAO CRUD Test on existing Booking
        try {
            List<BookingDetails> bookings = bookingDAO.getAllBookings("ALL", 1, 5);
            System.out.println("[OK] Retrieved " + bookings.size() + " booking(s) via BookingDAO.");

            if (!bookings.isEmpty()) {
                BookingDetails sample = bookings.get(0);
                Passenger tempPax = new Passenger();
                tempPax.setBookingId(sample.getBookingId());
                tempPax.setPassengerName("JDBC Temp Passenger");
                tempPax.setAge(30);
                tempPax.setGender("MALE");

                Passenger createdPax = passengerDAO.addPassenger(tempPax);
                System.out.println("[OK] Created Passenger ID: " + createdPax.getPassengerId() + " under PNR " + sample.getPnr());

                createdPax.setAge(31);
                passengerDAO.updatePassenger(createdPax);
                Passenger fetchedPax = passengerDAO.getPassengerById(createdPax.getPassengerId());
                System.out.println("[OK] Updated Passenger Age: " + fetchedPax.getAge());

                passengerDAO.deletePassenger(createdPax.getPassengerId());
                System.out.println("[OK] Deleted temporary test Passenger.");
            }
        } catch (SQLException ex) {
            System.err.println("[ERROR] Booking/Passenger DAO check failed: " + ex.getMessage());
        }

        System.out.println("=== Step 2 Verification Complete ===");
    }
}
