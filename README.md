# Railway Reservation Management System

A full-stack, college-grade DBMS web application built with **Java Servlets, JDBC, MySQL (InnoDB), Maven, Apache Tomcat, and HTML5/CSS3/JavaScript** following strict **MVC + DAO** architecture and **3NF** relational database design.

---

## 1. Technology Stack

- **Frontend:** HTML5, CSS3, Vanilla JavaScript (`Fetch API`)
- **Backend:** Java 11, Java Servlets 4.0 (`javax.servlet`)
- **Database:** MySQL 8.0 / 5.7+ (`InnoDB` engine)
- **Connectivity:** JDBC (`MySQL Connector/J 8.3.0`) with `PreparedStatement`
- **Security:** `jBCrypt` password hashing, `HttpSession` authentication, Role-Based Access Control (`USER` / `ADMIN`)
- **Build & Server:** Apache Maven (`war` packaging), Apache Tomcat 9.x

---

## 2. Project Structure

```text
railway-reservation/
├── database/
│   ├── database.sql          # Schema, constraints, indexes, and Indian Railways sample data
│   ├── views.sql             # SQL views (INNER JOIN, LEFT JOIN, RIGHT JOIN, GROUP BY, HAVING)
│   ├── procedures.sql        # Stored procedures with transactions, COMMIT & ROLLBACK
│   └── triggers.sql          # BEFORE/AFTER triggers enforcing seat & route invariants
├── src/
│   ├── main/
│   │   ├── java/
│   │   │   ├── model/        # Java entity classes & DTOs
│   │   │   ├── dao/          # JDBC Data Access Objects (PreparedStatement + transactions)
│   │   │   ├── controller/   # Java Servlets (Auth, Station, Train, Booking, Admin)
│   │   │   └── util/         # DBConnection, PasswordUtil, FareCalculator, ValidationUtil, SystemVerifier
│   │   ├── resources/
│   │   │   └── db.properties # Externalized MySQL credentials
│   │   └── webapp/
│   │       ├── css/          # styles.css
│   │       ├── js/           # app.js
│   │       ├── images/       # SVG logo & hero graphics
│   │       ├── WEB-INF/      # web.xml
│   │       └── *.html        # 13 responsive pages (User + Admin portals)
│   └── test/
│       └── java/
│           └── RailwaySystemIntegrationTest.java
├── pom.xml
└── README.md
```

---

## 3. Database ER Diagram (Mermaid)

```mermaid
erDiagram
    USERS ||--o{ BOOKINGS : places
    TRAINS ||--o{ TRAIN_ROUTES : follows
    STATIONS ||--o{ TRAIN_ROUTES : appears_in
    TRAINS ||--o{ SCHEDULES : runs_on
    TRAINS ||--o{ COACHES : has
    COACHES ||--o{ SEATS : contains
    SCHEDULES ||--o{ BOOKINGS : for_journey
    STATIONS ||--o{ BOOKINGS : source_of
    STATIONS ||--o{ BOOKINGS : destination_of
    BOOKINGS ||--|{ PASSENGERS : includes
    BOOKINGS ||--o| PAYMENTS : paid_by
    BOOKINGS ||--o| CANCELLATIONS : may_have
    SCHEDULES ||--o{ SEAT_RESERVATIONS : locks
    SEATS ||--o{ SEAT_RESERVATIONS : assigned_in
    PASSENGERS ||--o| SEAT_RESERVATIONS : occupies

    USERS {
        int user_id PK
        varchar name
        varchar email UK
        varchar password
        varchar phone UK
        varchar role
        timestamp created_at
    }
    TRAINS {
        int train_id PK
        varchar train_number UK
        varchar train_name
        varchar train_type
        tinyint active
    }
    STATIONS {
        int station_id PK
        varchar station_code UK
        varchar station_name
        varchar city
    }
    TRAIN_ROUTES {
        int route_id PK
        int train_id FK
        int station_id FK
        int stop_number
        time arrival_time
        time departure_time
        int day_number
    }
    SCHEDULES {
        int schedule_id PK
        int train_id FK
        date journey_date
        varchar schedule_status
    }
    COACHES {
        int coach_id PK
        int train_id FK
        varchar coach_number
        varchar coach_type
        int total_seats
    }
    SEATS {
        int seat_id PK
        int coach_id FK
        int seat_number
        varchar seat_type
    }
    BOOKINGS {
        int booking_id PK
        int user_id FK
        int schedule_id FK
        varchar pnr UK
        int source_station_id FK
        int destination_station_id FK
        timestamp booking_date
        decimal total_fare
        varchar booking_status
    }
    PASSENGERS {
        int passenger_id PK
        int booking_id FK
        varchar passenger_name
        int age
        varchar gender
    }
    PAYMENTS {
        int payment_id PK
        int booking_id FK
        decimal amount
        varchar payment_method
        varchar payment_status
        varchar transaction_id UK
        timestamp payment_date
    }
    CANCELLATIONS {
        int cancellation_id PK
        int booking_id FK
        timestamp cancellation_date
        decimal refund_amount
        varchar cancellation_reason
    }
    SEAT_RESERVATIONS {
        int reservation_id PK
        int schedule_id FK
        int seat_id FK
        int passenger_id FK
        varchar reservation_status
        tinyint active_lock
    }
```

---

## 4. Relational Schema & Normalization (3NF)

1. `users(user_id PK, name, email UK, password, phone UK, role, created_at)`
2. `trains(train_id PK, train_number UK, train_name, train_type, active)`
3. `stations(station_id PK, station_code UK, station_name, city)`
4. `train_routes(route_id PK, train_id FK, station_id FK, stop_number, arrival_time, departure_time, day_number)` — `UNIQUE(train_id, stop_number)`, `UNIQUE(train_id, station_id)`
5. `schedules(schedule_id PK, train_id FK, journey_date, schedule_status)` — `UNIQUE(train_id, journey_date)`
6. `coaches(coach_id PK, train_id FK, coach_number, coach_type, total_seats)` — `UNIQUE(train_id, coach_number)`
7. `seats(seat_id PK, coach_id FK, seat_number, seat_type)` — `UNIQUE(coach_id, seat_number)`
8. `bookings(booking_id PK, user_id FK, schedule_id FK, pnr UK, source_station_id FK, destination_station_id FK, booking_date, total_fare, booking_status)`
9. `passengers(passenger_id PK, booking_id FK, passenger_name, age, gender)`
10. `payments(payment_id PK, booking_id FK, amount, payment_method, payment_status, transaction_id UK, payment_date)`
11. `cancellations(cancellation_id PK, booking_id FK UK, cancellation_date, refund_amount, cancellation_reason)`
12. `seat_reservations(reservation_id PK, schedule_id FK, seat_id FK, passenger_id FK, reservation_status, active_lock)` — `UNIQUE(schedule_id, seat_id, active_lock)` prevents double-booking while allowing cancelled seats (`active_lock = NULL`) to be re-booked.

### Normalization Justification
- **1NF:** All attributes are atomic (e.g., passengers and seats are in separate tables rather than comma-separated lists).
- **2NF:** Every table uses a surrogate single-column PK (`*_id`), eliminating partial dependencies on composite keys.
- **3NF:** Non-key attributes depend solely on the primary key (e.g., `city` lives in `stations`, not duplicated in `train_routes` or `bookings`; `train_name` lives in `trains`, not in `schedules`).

---

## 5. DBMS Concepts Demonstrated

| Concept | Where Implemented |
|---|---|
| Primary & Candidate Keys | `user_id` / `email` / `phone`, `train_id` / `train_number`, `station_id` / `station_code`, `booking_id` / `pnr` |
| Foreign Keys & Referential Integrity | All child tables (`ON DELETE CASCADE` / `RESTRICT`, `ON UPDATE CASCADE`) |
| `UNIQUE`, `NOT NULL`, `CHECK` | `database/database.sql` (e.g., `chk_passengers_age`, `chk_bookings_stations`, `uk_active_seat_per_schedule`) |
| `INNER JOIN` | `views.sql` (`vw_booking_details`), `BookingDAO.java`, `TrainDAO.java` |
| `LEFT JOIN` | `views.sql` (`vw_schedule_seat_availability`, `vw_train_revenue_report`), `TrainDAO.getClassAvailability` |
| `RIGHT JOIN` | `views.sql` (`vw_station_traffic`) |
| `GROUP BY`, `HAVING`, Aggregates | `views.sql` (`vw_train_revenue_report`), `AdminDAO.getTrainRevenueReport` |
| Subqueries | `procedures.sql` (`sp_search_trains`), `TrainDAO.searchTrains`, `BookingDAO.createBookingTransaction` (`NOT EXISTS`) |
| Views | `database/views.sql` (5 views) |
| Stored Procedures | `database/procedures.sql` (`sp_search_trains`, `sp_cancel_booking`, `sp_admin_dashboard_stats`) |
| Triggers | `database/triggers.sql` (`trg_before_seat_reservation_insert`, `trg_after_booking_cancel_update`, `trg_before_route_insert`) |
| Transactions (`COMMIT` / `ROLLBACK` + `FOR UPDATE`) | `BookingDAO.createBookingTransaction`, `BookingDAO.cancelBookingTransaction`, `TrainDAO.addCoachWithSeats`, `sp_cancel_booking` |

---

## 6. Setup & Deployment Instructions

### Step A: Prerequisites
1. **Java JDK 11+** (ensure `JAVA_HOME` is set and `javac` is on `PATH`).
2. **Apache Maven 3.8+** (`mvn -version`).
3. **MySQL Server 8.0+** (or 5.7.6+).
4. **Apache Tomcat 9.x** (`javax.servlet` 4.0 compatible).

### Step B: Database Setup
Run the SQL scripts in order inside MySQL Workbench or MySQL CLI:

```bash
mysql -u root -p < database/database.sql
mysql -u root -p < database/views.sql
mysql -u root -p < database/procedures.sql
mysql -u root -p < database/triggers.sql
```

### Step C: Configure Credentials
Edit `src/main/resources/db.properties` with your MySQL username and password:

```properties
db.driver=com.mysql.cj.jdbc.Driver
db.url=jdbc:mysql://localhost:3306/railway_reservation?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata
db.username=root
db.password=YOUR_MYSQL_PASSWORD
```

### Step D: Compile, Test & Package with Maven

```bash
cd railway-reservation
mvn clean test package
```

To run the full database + concurrency integration check (`SystemVerifier`):

```bash
mvn test-compile exec:java
```

*(Alternatively, run `util.SystemVerifier.main` directly from IntelliJ IDEA / Eclipse / VS Code.)*

### Step E: Deploy to Apache Tomcat 9
1. Copy `target/railway-reservation.war` into `<TOMCAT_HOME>/webapps/`.
2. Start Tomcat (`<TOMCAT_HOME>/bin/startup.bat` on Windows or `startup.sh` on Linux/macOS).
3. Open your browser at:
   `http://localhost:8080/railway-reservation/`

---

## 7. Sample Login Credentials

| Role | Email | Password |
|---|---|---|
| **Admin** | `admin@railreserve.in` | `Admin@123` |
| **Passenger** | `rahul@example.com` | `User@123` |
| **Passenger** | `priya@example.com` | `User@123` |

*(On first application startup, `AppStartupListener` upgrades the seeded placeholder BCrypt strings in MySQL to cryptographically verified `jBCrypt` hashes for these credentials.)*

---

## 8. SQL & DBMS Viva Questions and Answers

1. **How does the system prevent two users from booking the same seat simultaneously?**
   - In Java (`BookingDAO.createBookingTransaction`), we set `conn.setAutoCommit(false)`, lock the `schedules` row and candidate `seats` rows using `SELECT ... FOR UPDATE`, and insert into `seat_reservations` before calling `conn.commit()`.
   - At the MySQL schema level, `seat_reservations` uses a stored generated column `active_lock` (`1` when `BOOKED`, `NULL` when `CANCELLED`) with `UNIQUE (schedule_id, seat_id, active_lock)`. Even if two transactions somehow raced, MySQL rejects the second `BOOKED` row with duplicate key error `1062` and rolls back.

2. **Why use a generated `active_lock` column instead of `UNIQUE(schedule_id, seat_id)`?**
   - If `(schedule_id, seat_id)` were plain `UNIQUE`, cancelling a ticket (`reservation_status = 'CANCELLED'`) would still block future passengers from booking that seat on the same schedule. Since SQL treats `NULL` as distinct in unique indexes, setting `active_lock = NULL` on cancellation preserves audit history while freeing the seat immediately.

3. **How is 3NF achieved in this schema?**
   - All repeating groups (passengers, seats, route stops) are decomposed into separate tables (1NF); single-column surrogate PKs prevent partial dependencies (2NF); and transitive dependencies like `station_id -> city` or `train_id -> train_name` are kept in `stations` and `trains` rather than duplicated in `bookings` or `schedules` (3NF).

4. **What is the difference between `INNER JOIN`, `LEFT JOIN`, and `RIGHT JOIN` in this project?**
   - `INNER JOIN` in `vw_booking_details` returns bookings that match users, schedules, trains, and stations.
   - `LEFT JOIN` in `vw_schedule_seat_availability` returns all physical seats even when they have no matching `BOOKED` row in `seat_reservations`.
   - `RIGHT JOIN` in `vw_station_traffic` ensures every station in `stations` appears in the report even if no `train_routes` row references it yet.

5. **Why use `PreparedStatement` instead of `Statement`?**
   - `PreparedStatement` pre-compiles SQL and binds parameters safely, preventing SQL injection attacks and improving repeated query performance.

6. **What happens on a booking failure mid-transaction?**
   - Inside `BookingDAO`, the `catch` block calls `conn.rollback()`, undoing partial inserts into `bookings`, `passengers`, `seat_reservations`, and `payments` so the database never enters an inconsistent state (Atomicity in ACID).

7. **Why not rely solely on database triggers for seat allocation?**
   - Business workflows like dynamic PNR generation, fare calculation, multi-passenger batching, and HTTP error reporting belong in the Java service/DAO transaction layer, while triggers enforce low-level data invariants (`trg_before_seat_reservation_insert`).

8. **How does train search ensure stations are visited in the right direction?**
   - `train_routes` is self-joined twice (`r_src` for source, `r_dst` for destination) on the same `train_id`, filtered by `r_src.stop_number < r_dst.stop_number`.

9. **What is a candidate key in your schema?**
   - In `users`: `user_id`, `email`, and `phone` are all candidate keys; `user_id` is chosen as the Primary Key, while `email` and `phone` have `UNIQUE` constraints. Similarly, `pnr` in `bookings` and `train_number` in `trains` are candidate keys.

10. **How are passwords secured?**
    - Passwords are salted and hashed with **BCrypt** (`jBCrypt`, cost factor 10) in `PasswordUtil` before storage, and `User.password` is marked `transient` so Gson never serializes it into API JSON responses.
