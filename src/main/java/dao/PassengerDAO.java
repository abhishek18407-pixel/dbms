package dao;

import model.Passenger;
import util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO for CRUD operations on the passengers table using PreparedStatement.
 */
public class PassengerDAO {

    public Passenger addPassenger(Passenger passenger) throws SQLException {
        String sql = "INSERT INTO passengers (booking_id, passenger_name, age, gender) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, passenger.getBookingId());
            ps.setString(2, passenger.getPassengerName().trim());
            ps.setInt(3, passenger.getAge());
            ps.setString(4, passenger.getGender().trim().toUpperCase());
            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    passenger.setPassengerId(keys.getInt(1));
                }
            }
            return passenger;
        }
    }

    public Passenger getPassengerById(int passengerId) throws SQLException {
        String sql = "SELECT passenger_id, booking_id, passenger_name, age, gender FROM passengers WHERE passenger_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, passengerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public List<Passenger> getPassengersByBookingId(int bookingId) throws SQLException {
        String sql = "SELECT passenger_id, booking_id, passenger_name, age, gender FROM passengers WHERE booking_id = ? ORDER BY passenger_id ASC";
        List<Passenger> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, bookingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public boolean updatePassenger(Passenger passenger) throws SQLException {
        String sql = "UPDATE passengers SET passenger_name = ?, age = ?, gender = ? WHERE passenger_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, passenger.getPassengerName().trim());
            ps.setInt(2, passenger.getAge());
            ps.setString(3, passenger.getGender().trim().toUpperCase());
            ps.setInt(4, passenger.getPassengerId());
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deletePassenger(int passengerId) throws SQLException {
        String sql = "DELETE FROM passengers WHERE passenger_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, passengerId);
            return ps.executeUpdate() > 0;
        }
    }

    private Passenger mapRow(ResultSet rs) throws SQLException {
        Passenger p = new Passenger();
        p.setPassengerId(rs.getInt("passenger_id"));
        p.setBookingId(rs.getInt("booking_id"));
        p.setPassengerName(rs.getString("passenger_name"));
        p.setAge(rs.getInt("age"));
        p.setGender(rs.getString("gender"));
        return p;
    }
}
