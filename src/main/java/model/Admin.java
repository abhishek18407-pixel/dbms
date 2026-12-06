package model;

import java.sql.Timestamp;

/**
 * Administrator entity extending User with role defaulted to ADMIN.
 */
public class Admin extends User {

    public Admin() {
        setRole("ADMIN");
    }

    public Admin(int userId, String name, String email, String password, String phone, Timestamp createdAt) {
        super(userId, name, email, password, phone, "ADMIN", createdAt);
    }

    public int getAdminId() {
        return getUserId();
    }

    public void setAdminId(int adminId) {
        setUserId(adminId);
    }
}
