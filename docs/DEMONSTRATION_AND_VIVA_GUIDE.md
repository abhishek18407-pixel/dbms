# Railway Reservation Management System — Final Audit, Demonstration & Viva Guide

---

## Part 1: Complete Project Verification Audit

### 1.1 Codebase Inventory (Post-Cleanup)
- **Database Scripts (`database/` — 6 files):**
  - `database.sql` (13 InnoDB tables, PKs, FKs, UNIQUE & CHECK constraints, seeded sample stations/trains/routes/schedules/coaches/seats)
  - `views.sql` (5 SQL views: `vw_booking_details`, `vw_schedule_seat_availability`, `vw_train_revenue_report`, `vw_station_traffic`, `vw_passenger_tickets`)
  - `procedures.sql` (3 stored procedures: `sp_search_trains`, `sp_cancel_booking`, `sp_admin_dashboard_stats`)
  - `triggers.sql` (3 triggers: `trg_before_seat_reservation_insert`, `trg_after_booking_cancel_update`, `trg_before_route_insert`)
  - `step11_refunds.sql` & `step12_admin_updates.sql` (non-destructive schema migrations)
- **Java Backend (`src/main/java/` — 55 files):**
  - `controller/` (12): `AuthServlet`, `AdminAuthServlet`, `StationServlet`, `TrainController`, `BookingController`, `PNRController`, `BookingHistoryController`, `CancellationController`, `PaymentController`, `TicketPdfController`, `AdminServlet`, `SessionHelper`
  - `service/` (7): `AuthService`, `TrainService`, `BookingService`, `PNRService`, `PaymentService`, `CancellationService`, `TicketPdfService`
  - `dao/` (11): `UserDAO`, `StationDAO`, `TrainDAO`, `ScheduleDAO`, `AvailabilityDAO`, `BookingDAO`, `PassengerDAO`, `PaymentDAO`, `CancellationDAO`, `RefundDAO`, `AdminDAO`
  - `model/` (17): `User`, `Admin`, `Train`, `Station`, `TrainRoute`, `Schedule`, `Coach`, `Seat`, `Booking`, `BookingDetails`, `Passenger`, `Payment`, `Cancellation`, `Refund`, `SeatReservation`, `TrainAvailability`, `TrainSearchResult`
  - `util/` (7): `DBConnection`, `PasswordUtil`, `JsonUtil`, `ValidationUtil`, `FareCalculator`, `AppStartupListener`, `SystemVerifier`
  - Root: `Main.java`
- **JUnit Test Suite (`src/test/java/` — 10 files):** `AuthModuleTest`, `BookingModuleTest`, `PaymentAndTicketModuleTest`, `RailwaySystemIntegrationTest`, `ServletIntegrationTest`, `Step11CancellationAndRefundTest`, `Step12AdminModuleTest`, `Step9BookingWorkflowTest`, `TicketManagementModuleTest`, `TrainSearchModuleTest`
- **Frontend (`src/main/webapp/`):** `25` active HTML pages, `12` modular JavaScript files (`webapp/js/`), `css/styles.css`, `images/rail-logo.svg`, `images/train-hero.svg`, `WEB-INF/web.xml`

### 1.2 Audit Checks & Fixes Applied
| Audit Area | Verification Performed | Findings & Fixes Applied | Status |
| :--- | :--- | :--- | :--- |
| **Duplicate / Unused Files** | Scanned incoming HTML references, JS imports, `web.xml` mappings, and Java imports | Removed 3 unreferenced duplicate/stub files: `BookingServlet.java`, `TrainServlet.java`, `trains.html`. Synced documentation counts to `55` Java files / `25` HTML pages / exact `database/` filenames. | **Fixed & Verified** |
| **Frontend Links & DOM IDs** | Verified all relative `href`/`src` paths and JS `getElementById()` references across all 25 HTML pages | `0` broken static links, `0` missing HTML targets in JS, `0` missing DOM IDs, `0` duplicate element IDs per page. | **Verified (Static)** |
| **Java Imports & Method Resolution** | Cross-checked all internal imports (`controller`, `service`, `dao`, `model`, `util`) and `SystemVerifier`/JUnit calls | `0` missing imports, `0` missing called methods, balanced braces across all `.java` and `.js` files. | **Verified (Static)** |
| **Servlet API & UI Alignment** | Matched every `api/...` path called in HTML/JS against `web.xml` and `switch(path)` blocks | `100%` of Passenger & Admin UI endpoints matched in Servlets. | **Verified (Static)** |
| **Database Schema & DAO SQL** | Cross-checked all qualified column references in the 11 DAOs against `database.sql` | `0` mismatched columns or missing tables; `13` InnoDB tables verified in 3NF. | **Verified (Static)** |
| **Security & Concurrency** | Audited password hashing, SQL parameterization, sessions, role guards, and transactions | `PasswordUtil` uses `jBCrypt` (`cost=10`), `AppStartupListener` hashes sample accounts on startup, `100%` DAOs use `PreparedStatement`, `SessionHelper.requireAdmin()` protects all admin APIs, transactions use `setAutoCommit(false)` + `rollbackQuietly()` + `resetAutoCommitQuietly()`. | **Verified (Static)** |
| **Live Compilation & Execution** | Checked available runtimes on local machine | `javac` (JDK), `mvn`, `mysql`, and Tomcat are **not installed** in this authoring environment (`java` JRE 1.8 only). `mvn test`, `SystemVerifier`, and live UI flows could not be executed locally. | **Pending Live Run** |

---

## Part 2: Pre-Demo Setup & 12-Step College Demonstration Sequence

### 2.1 Pre-Demonstration Environment Setup (On Lab / Presentation Machine)
1. **Verify Tools:** Ensure **JDK 11+**, **Apache Maven 3.x**, **MySQL 8.0+**, and **Apache Tomcat 9** are installed.
2. **Initialize MySQL Schema & Objects:**
   ```sql
   SOURCE database/database.sql;
   SOURCE database/views.sql;
   SOURCE database/procedures.sql;
   SOURCE database/triggers.sql;
   ```
3. **Verify DB Credentials:** Check `src/main/resources/db.properties` (`db.url`, `db.username`, `db.password`).
4. **Run Tests & Build WAR:**
   ```bash
   mvn clean test package
   ```
5. **Deploy & Launch:** Deploy `target/railway-reservation.war` to Tomcat `webapps/` (as `railway-reservation` or `ROOT`) and start Tomcat. Wait for `AppStartupListener` log confirmation (seeds valid BCrypt hashes for sample accounts on startup).

### 2.2 12-Step Live Demonstration Sequence
- **Demo Credentials (Seeded):**
  - **Passenger:** `rahul@example.com` / `User@123` (or register a fresh passenger in Step 2)
  - **Admin:** `admin@railreserve.in` / `Admin@123`

| Step | Action | URL / Screen | Exact Steps & What to Explain to Examiner |
| :---: | :--- | :--- | :--- |
| **1** | **Open Home Page** | `index.html` | Show responsive hero banner, navbar, quick search widget, popular routes, and MVC overview. |
| **2** | **Register a Passenger** | `register.html` | Enter full name, unique email, 10-digit phone, password (`>= 6` chars), confirm password. Show client + server validation and BCrypt storage in `users`. |
| **3** | **Login as Passenger** | `login.html` | Sign out and log back in (or log in as `rahul@example.com`). Point out `HttpSession` + `HttpOnly` session cookie and landing on `dashboard.html`. |
| **4** | **Search for a Train** | `search-trains.html` -> `train-results.html` | Choose `MAS` (Chennai) → `SBC` (Bengaluru), date = tomorrow (anchored dynamically via `CURDATE() + 1` in `database.sql`). Explain multi-stop query (`r_src.stop_number < r_dst.stop_number`). |
| **5** | **Select a Train & Class** | `booking.html` | Pick a train (e.g., Shatabdi / Vande Bharat) and select a coach class (`CC` or `EC`). Click **Refresh Availability** to show live DB seat count. |
| **6** | **Enter Passenger Details** | `passenger-details.html` | Add 2 passengers (Name, Age, Gender, Berth Preference). Highlight real-time server fare breakdown from `FareCalculator` (base fare, reservation fee, convenience fee, 5% GST). Confirm → `PENDING` booking + unique **10-digit PNR** generated inside transaction with `FOR UPDATE` locks. |
| **7** | **Complete Simulated Payment** | `payment.html` | Optionally test **FAILED** outcome once to show booking stays `PENDING` safely, then pick **UPI** / **SUCCESS**. Show clear academic simulation notice (no card/PIN stored) and unique `TXN-...` reference saved in `payments`. |
| **8** | **Generate & Display Ticket** | `e-ticket.html` | View confirmed booking status, seat numbers (`COACH-SEAT`), and passenger manifest. Click **Download PDF E-Ticket** (`api/tickets/pdf`) to stream the **OpenPDF** ticket file. |
| **9** | **Check PNR Status** | `pnr-status.html` | Copy the 10-digit PNR, open PNR Enquiry from top navbar, search, and show complete train itinerary, passenger berths, and `SUCCESS` payment status. |
| **10** | **Cancel the Ticket** | `my-bookings.html` -> `cancel-ticket.html` | Open `My Bookings`, click **Cancel Ticket**. Point out configurable charge breakdown (`90%` refund if `>= 48h`), confirm modal, and show `booking_status = CANCELLED`, `seat_reservations = CANCELLED` (seats released!), and `refunds` entry. Search train again to prove seats increased back! |
| **11** | **Login as Admin** | `admin-login.html` -> `admin-dashboard.html` | Log in with `admin@railreserve.in` / `Admin@123`. Explain strict `ADMIN` role enforcement (`SessionHelper.requireAdmin`). Inspect live KPI stats, revenue view (`vw_train_revenue_report`), payments, and cancellations. |
| **12** | **Train & Station Management** | `manage-trains.html`, `manage-stations.html`, `manage-schedules.html` | Add a test station or schedule (`DATE_ADD`), view coach/route details on `edit-train.html`, and verify new schedule appears immediately in passenger search. |

---

## Part 3: College-Level Viva Questions & Answers (46 Questions)

### Category A: DBMS Fundamentals (Q1–Q5)
1. **What is a DBMS, and why did you use MySQL instead of flat files for this project?**
   A Database Management System manages structured data persistently while enforcing constraints, concurrency control, and crash recovery. Flat files suffer from data redundancy, lack atomic multi-record transactions, cannot prevent two users booking the same berth simultaneously, and lack declarative foreign-key integrity.
2. **What is the difference between Schema and Instance?**
   The *schema* is the structural blueprint defined by `CREATE TABLE` in `database.sql` (table names, columns, data types, constraints). An *instance* is the actual snapshot of rows stored in the tables at a particular moment (e.g., current bookings and reservations).
3. **Explain the three levels of DBMS architecture (ANSI-SPARC).**
   *External level* (SQL Views such as `vw_booking_details` and `vw_passenger_tickets`), *Conceptual level* (all 13 normalized base tables and relationships), and *Internal level* (InnoDB B+Tree indexes, row storage, and generated `STORED` columns).
4. **What is data independence, and how does this project achieve logical data independence?**
   Data independence allows changing one schema layer without breaking higher layers. SQL Views (`views.sql`) and the `DAO` layer shield frontend JS and Java Servlets from minor physical or table reorganizations.
5. **Why did you choose the InnoDB storage engine over MyISAM in MySQL?**
   InnoDB supports ACID transactions (`COMMIT`/`ROLLBACK`), row-level locking (`SELECT ... FOR UPDATE`), crash recovery, and foreign-key referential integrity—all essential for safe ticket reservation and cancellation, whereas MyISAM uses table-level locks and ignores foreign keys.

### Category B: SQL Commands — DDL, DML, DQL, DCL, TCL (Q6–Q9)
6. **Distinguish between DDL, DML, DQL, DCL, and TCL with examples from this project.**
   - **DDL:** `CREATE TABLE`, `ALTER TABLE` (`step12_admin_updates.sql`), `CREATE VIEW`, `CREATE PROCEDURE`, `CREATE TRIGGER`.
   - **DML:** `INSERT INTO bookings ...`, `UPDATE schedules ...`, `DELETE FROM trains ...`.
   - **DQL:** `SELECT ... FROM trains JOIN schedules ...`.
   - **TCL:** `SET autocommit = 0`, `COMMIT`, `ROLLBACK`.
   - **DCL:** `GRANT`, `REVOKE` for MySQL user privileges.
7. **What is the difference between `DELETE`, `TRUNCATE`, and `DROP`?**
   `DELETE` removes selected rows via `WHERE`, fires `DELETE` triggers, and can be rolled back. `TRUNCATE` deallocates all rows of a table without firing row triggers (DDL-like reset). `DROP` removes both data and the table schema itself.
8. **How does `ON DELETE CASCADE` differ from `ON DELETE RESTRICT` in your schema?**
   `ON DELETE RESTRICT` (e.g., `bookings.user_id -> users.user_id` and `bookings.schedule_id -> schedules.schedule_id`) blocks deleting a user or train schedule that already has bookings, preserving financial/booking audit history. `ON DELETE CASCADE` (e.g., `passengers.booking_id -> bookings.booking_id`) automatically cleans up child rows when a parent booking is deleted.
9. **What is the difference between `WHERE` and `HAVING` clauses?**
   `WHERE` filters individual rows *before* grouping (e.g., `WHERE t.active = 1 AND s.journey_date = ?`), whereas `HAVING` filters aggregated groups *after* `GROUP BY` (used in `vw_train_revenue_report`).

### Category C: Keys & Constraints (Q10–Q14)
10. **Define Primary Key, Candidate Key, Super Key, and Surrogate Key using `users` and `trains`.**
    A *Super Key* uniquely identifies rows (e.g., `{user_id}`, `{email}`, `{email, name}`). A *Candidate Key* is a minimal super key (`user_id`, `email`, `phone` in `users`; `train_id`, `train_number` in `trains`). We chose `user_id` / `train_id` as numeric `AUTO_INCREMENT` *Surrogate Primary Keys* for compact foreign keys and enforced `email`, `phone`, `train_number`, `pnr`, and `station_code` via `UNIQUE` constraints.
11. **What is a Foreign Key and what is Referential Integrity?**
    A Foreign Key (`bookings.schedule_id`) references a Primary Key (`schedules.schedule_id`) in another table. Referential integrity guarantees no booking can point to a nonexistent schedule, user, or station.
12. **Explain the Composite Unique Keys used in `train_routes` and `schedules`.**
    `train_routes` enforces `UNIQUE (train_id, stop_number)` (a train cannot have two Stop #2s) and `UNIQUE (train_id, station_id)` (a linear route cannot revisit the exact same station twice). `schedules` enforces `UNIQUE (train_id, journey_date)` so a train runs at most one schedule per date.
13. **What `CHECK` constraints exist in the schema?**
    `users.role IN ('USER','ADMIN')`, `CHAR_LENGTH(phone) >= 10`, `trains.train_type` allowed Indian Rail categories, `coaches.coach_type IN ('1A','2A','3A','SL','CC','EC')`, `passengers.age BETWEEN 1 AND 120`, `bookings.source_station_id <> destination_station_id`, and status enums across bookings, schedules, payments, and refunds.
14. **Difference between `PRIMARY KEY` and `UNIQUE` constraint?**
    A table has only one `PRIMARY KEY` which implicitly disallows `NULL` values. A table can have multiple `UNIQUE` constraints (e.g., `email` and `phone` in `users`), and SQL allows `NULL`s in `UNIQUE` columns (utilized by `active_lock` in `seat_reservations`!).

### Category D: Normalization (Q15–Q19)
15. **What is Normalization, and what anomalies does it prevent?**
    Normalization decomposes tables into well-structured relations to eliminate data redundancy and prevent *Insertion anomalies*, *Update anomalies*, and *Deletion anomalies*.
16. **How does your database satisfy First Normal Form (1NF)?**
    Every attribute is atomic with no repeating groups or comma-separated arrays. Multiple passengers on one booking are stored as individual rows in `passengers`, physical seats in `seats`, and stops in `train_routes`.
17. **How does your database satisfy Second Normal Form (2NF)?**
    Every table uses a single-column surrogate Primary Key (`INT AUTO_INCREMENT`), so there are no composite primary keys and therefore no partial functional dependencies on part of a primary key.
18. **How does your database satisfy Third Normal Form (3NF)?**
    There are no transitive dependencies (`non-key -> non-key`): `bookings` stores `user_id` and `schedule_id` instead of repeating passenger email/phone or train name; `train_routes` stores `station_id` instead of duplicating `station_name`/`city`/`state`; `seats` stores `coach_id` instead of repeating `coach_type`.
19. **What is BCNF and when would you intentionally denormalize?**
    Boyce-Codd Normal Form requires every non-trivial determinant to be a candidate key. Controlled denormalization (or indexed materialized summaries) is only done when read-heavy analytics (`vw_train_revenue_report`) cannot tolerate runtime joins at extreme scale—which SQL Views handle cleanly here without corrupting base table normalization.

### Category E: Joins & Subqueries (Q20–Q23)
20. **Explain `INNER JOIN`, `LEFT JOIN`, and `RIGHT JOIN` as used in `views.sql`.**
    - `INNER JOIN` (`vw_booking_details`): returns bookings only where matching `users`, `schedules`, `trains`, and `stations` rows exist.
    - `LEFT JOIN` (`vw_schedule_seat_availability`): keeps all seats in a coach even if zero rows match in `seat_reservations`, allowing `COUNT(st.seat_id) - COUNT(sr.reservation_id)` to count available seats accurately.
    - `RIGHT JOIN` (`vw_station_traffic`): retains every station in `stations` even if it has zero route stops or zero bookings yet.
21. **How does `TrainDAO` perform multi-stop train search using a self-join?**
    It joins `train_routes` twice on the same `train_id` with two aliases (`r_src` for source station and `r_dst` for destination station) and filters `WHERE r_src.stop_number < r_dst.stop_number`, guaranteeing the train travels in the right direction!
22. **Why does `vw_booking_details` use a correlated subquery on `payments`?**
    If a booking had a `FAILED` payment attempt followed by a `SUCCESS` retry, joining `payments` directly would duplicate booking rows. The subquery `(SELECT MAX(p2.payment_id) FROM payments p2 WHERE p2.booking_id = b.booking_id)` selects strictly the latest payment row per booking.
23. **Difference between `COUNT(*)` and `COUNT(column_name)` in SQL?**
    `COUNT(*)` counts all rows in the group (including `NULL`s), whereas `COUNT(sr.reservation_id)` counts only non-`NULL` values—which is why subtracting `COUNT(sr.reservation_id)` from `COUNT(st.seat_id)` after a `LEFT JOIN` computes unbooked seats accurately!

### Category F: Transactions, ACID & Concurrency (Q24–Q28)
24. **Explain all four ACID properties in the context of `BookingDAO.createBookingTransaction()`.**
    - **Atomicity:** Either `bookings`, `passengers`, and `seat_reservations` all succeed and `COMMIT`, or all changes `ROLLBACK` together.
    - **Consistency:** CHECK constraints, total fare integrity, and seat counts stay valid before and after transactions.
    - **Isolation:** `SELECT ... FOR UPDATE` serializes concurrent seat grabs so transactions don't read stale availability.
    - **Durability:** Once `conn.commit()` returns, InnoDB persists the booking in redo logs/disk.
25. **What is a Dirty Read, Non-Repeatable Read, and Phantom Read?**
    *Dirty read:* reading uncommitted changes of another transaction. *Non-repeatable read:* reading the same row twice and seeing different values because another txn updated it. *Phantom read:* re-running a range query (`NOT EXISTS (...) LIMIT ?`) and seeing newly inserted rows. MySQL InnoDB default `REPEATABLE READ` + `FOR UPDATE` prevents lost updates and double booking.
26. **How does pessimistic locking (`SELECT ... FOR UPDATE`) work during booking?**
    First `BookingDAO` locks the `schedules` row (`WHERE schedule_id = ? FOR UPDATE`) to serialize concurrent buyers targeting the same train run, then queries unbooked `seats` with `FOR UPDATE`, preventing another concurrent transaction from picking those exact `seat_id`s until `COMMIT` or `ROLLBACK`.
27. **What happens if a deadlock or exception occurs mid-booking?**
    The `catch` block calls `DBConnection.rollbackQuietly(conn)`, reverting `bookings`, `passengers`, and `seat_reservations` inserts cleanly, and the `finally` block calls `DBConnection.resetAutoCommitQuietly(conn)` so the connection state is never poisoned.
28. **Explain how your project avoids holding database locks while waiting for user payment.**
    `BookingService` commits a `PENDING` reservation with locked seats quickly inside one short DB transaction, returns a PNR, and lets the user take time on `payment.html`. Then `PaymentService` runs a second fast transaction to mark `payments = SUCCESS` and `bookings = CONFIRMED` (never holding JDBC locks across HTTP think-time!).

### Category G: JDBC (Java Database Connectivity) (Q29–Q33)
29. **What are the core JDBC interfaces used in your DAOs?**
    `DriverManager` (in `DBConnection.getConnection()`), `Connection`, `PreparedStatement`, `ResultSet`, and `Statement.RETURN_GENERATED_KEYS`.
30. **Why did you use `PreparedStatement` instead of `Statement` everywhere?**
    `PreparedStatement` separates SQL syntax from bound parameter values (`?`), completely preventing **SQL injection**, enabling database execution plan reuse, and safely handling dates/decimals/strings.
31. **How do you retrieve auto-generated primary keys (`booking_id`, `passenger_id`) in JDBC?**
    By passing `Statement.RETURN_GENERATED_KEYS` when preparing the `INSERT` statement and reading `ps.getGeneratedKeys()` after `executeUpdate()`.
32. **Why is `try-with-resources` critical in JDBC?**
    `Connection`, `PreparedStatement`, and `ResultSet` implement `AutoCloseable`. `try-with-resources` guarantees deterministic closing even if `SQLException` occurs, preventing MySQL connection exhaustion and cursor leaks.
33. **How does `DBConnection.java` avoid hardcoding credentials in Java source?**
    It loads `db.driver`, `db.url`, `db.username`, and `db.password` from `src/main/resources/db.properties` via classloader `getResourceAsStream` (with optional `System.getProperty` overrides for flexible test deployment).

### Category H: Java Servlets, MVC & Security (Q34–Q38)
34. **Explain the Servlet lifecycle in Apache Tomcat.**
    Tomcat loads the Servlet class, calls `init()` once, routes concurrent HTTP requests onto worker threads calling `service()` → `doGet()`/`doPost()`/`doPut()`/`doDelete()`, and invokes `destroy()` on shutdown. `AppStartupListener` (`ServletContextListener`) runs `contextInitialized()` even earlier on startup.
35. **How does MVC architecture map to your codebase?**
    **Model:** `model/*` + `dao/*` + MySQL tables. **View:** `25` HTML5 + CSS3 + JS pages consuming JSON. **Controller:** `11` Servlets + `SessionHelper` parsing requests, enforcing auth/roles, delegating to `service/*`, and serializing responses via `JsonUtil` (Gson).
36. **How are passwords secured in this project?**
    `PasswordUtil` uses `jBCrypt` (`BCrypt.hashpw(plain, BCrypt.gensalt(10))`), generating a unique per-user random salt and slow adaptive Blowfish hash (`$2a$10$...`). Passwords are verified via constant-time `BCrypt.checkpw()` and never exposed in JSON responses.
37. **Explain how Admin authorization is enforced on the server.**
    `AdminAuthServlet` verifies `BCrypt` AND confirms `"ADMIN".equalsIgnoreCase(user.getRole())`. Every protected route in `AdminServlet`, plus write operations (`POST`/`PUT`/`DELETE`) in `TrainController` and `StationServlet`, immediately calls `SessionHelper.requireAdmin(req, resp)` returning HTTP `401` if logged out or HTTP `403` if logged in as a regular `USER`.
38. **Why does the server recalculate fares (`FareCalculator`) instead of trusting fare sent from browser JS?**
    Client JavaScript/query params can be tampered with in DevTools or `curl`. `BookingDAO` recomputes stops (`dstStop - srcStop`), coach class base rate, train multiplier, reservation fee, convenience fee, and 5% AC GST on the server inside the booking transaction.

### Category I: HTML, CSS & JavaScript (Q39–Q41)
39. **How do frontend pages communicate with Java Servlets without full-page reloads?**
    `app.js` wraps the browser `fetch()` API inside `RailApp.api()`, sending `credentials: 'same-origin'` (attaching the Tomcat `JSESSIONID` cookie), `Content-Type: application/json`, toggleable loading spinners, toast alerts, and consistent JSON error handling.
40. **How do you prevent Cross-Site Scripting (XSS) when rendering database values in JavaScript?**
    Dynamic text values (`trainName`, `passengerName`, station names, PNR, cancellation reason) are passed through `RailApp.escapeHtml(...)` before insertion into `innerHTML`, neutralizing `<`, `>`, `&`, `"`, and `'`.
41. **How does your frontend handle responsive layout and confirmation UX?**
    `css/styles.css` uses CSS Grid/Flexbox (`grid-4`, `class-grid`, sidebar shell for Admin pages, mobile nav toggle) plus reusable confirmation modals (`RailApp.confirmDialog`) before destructive cancellations or admin deletions.

### Category J: Project-Specific Database & System Design (Q42–Q46)
42. **How does the `active_lock` column in `seat_reservations` solve double booking AND re-booking after cancellation?**
    `active_lock` is a MySQL generated column:
    `TINYINT GENERATED ALWAYS AS (CASE WHEN reservation_status = 'BOOKED' THEN 1 ELSE NULL END) STORED` paired with `UNIQUE (schedule_id, seat_id, active_lock)`. While `BOOKED`, `active_lock = 1`, so a second active insert hits duplicate key error `1062` (strict DB lock). Once cancelled (`reservation_status = 'CANCELLED'`), `active_lock` becomes `NULL`, and because SQL `UNIQUE` indexes allow multiple `NULL`s, the exact same seat can safely be re-booked by another passenger while preserving full audit history of the cancelled reservation!
43. **Why does `pnr` have a `UNIQUE` constraint and how is collision avoided?**
    `bookings.pnr` has `uk_bookings_pnr UNIQUE (pnr)`. `PNRService` generates a 10-digit numeric string (non-zero leading digit) inside the booking flow and checks uniqueness/retries if a collision ever occurs before commit, ensuring PNRs are generated strictly as part of valid booking transactions.
44. **Explain the time-tiered cancellation charge policy implemented in `CancellationService` & `FareCalculator`.**
    Cancellation is blocked (`HTTP 400`) if the booking is already `CANCELLED`, schedule is `DEPARTED`, or journey date is in the past. Otherwise, hours remaining before departure determine the refund: `>= 48h` -> `90%` refund (`10%` fee); `>= 12h` -> `75%` refund (`25%` fee); `< 12h` -> `50%` refund (`50%` fee).
45. **How do Triggers reinforce application-layer cancellation and booking rules at the DB level?**
    `trg_before_seat_reservation_insert` blocks reservations on `CANCELLED` schedules and rejects duplicate active seat bookings even for direct SQL clients, while `trg_after_booking_cancel_update` automatically flips matching active `seat_reservations` to `CANCELLED` whenever `bookings.booking_status` transitions to `CANCELLED`.
46. **How is the downloadable e-ticket PDF generated securely?**
    `TicketPdfController` requires an authenticated session, verifies booking ownership (or `ADMIN` role), verifies `booking_status = 'CONFIRMED'`, formats the full itinerary/fare/passenger table via `TicketPdfService` (`OpenPDF 1.3.39`), and streams bytes with `Content-Type: application/pdf` and `Content-Disposition: attachment; filename="e-ticket-<PNR>.pdf"`.
