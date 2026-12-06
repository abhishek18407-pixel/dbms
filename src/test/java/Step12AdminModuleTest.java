import controller.AdminAuthServlet;
import controller.AdminServlet;
import controller.SessionHelper;
import model.Admin;
import model.Schedule;
import model.Station;
import model.Train;
import model.User;
import org.junit.Test;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Step 12 unit & authorization tests for Admin model, AdminAuthServlet,
 * AdminServlet access control, and Station/Train/Schedule admin DTOs.
 */
public class Step12AdminModuleTest {

    private HttpSession mockSession(Map<String, Object> attrs) {
        return (HttpSession) Proxy.newProxyInstance(
                HttpSession.class.getClassLoader(),
                new Class[]{HttpSession.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setAttribute":
                            attrs.put(String.valueOf(args[0]), args[1]);
                            return null;
                        case "getAttribute":
                            return attrs.get(String.valueOf(args[0]));
                        case "setMaxInactiveInterval":
                        case "invalidate":
                            return null;
                        default:
                            return null;
                    }
                });
    }

    private HttpServletRequest mockRequest(String pathInfo, HttpSession session, String jsonBody) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getPathInfo": return pathInfo;
                        case "getSession": return session;
                        case "getCharacterEncoding": return "UTF-8";
                        case "getReader": return new BufferedReader(new StringReader(jsonBody != null ? jsonBody : "{}"));
                        default: return null;
                    }
                });
    }

    private HttpServletResponse mockResponse(int[] statusOut, StringWriter bodyOut) {
        PrintWriter writer = new PrintWriter(bodyOut);
        return (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(),
                new Class[]{HttpServletResponse.class},
                (proxy, method, args) -> {
                    if ("setStatus".equals(method.getName())) {
                        statusOut[0] = (Integer) args[0];
                        return null;
                    }
                    if ("getWriter".equals(method.getName())) return writer;
                    return null;
                });
    }

    @Test
    public void testAdminModelDefaultsToAdminRole() {
        Admin admin = new Admin(1, "System Admin", "admin@railreserve.in", "hashed", "9800000001", new Timestamp(System.currentTimeMillis()));
        assertEquals("ADMIN", admin.getRole());
        assertEquals(1, admin.getAdminId());
    }

    @Test
    public void testAdminServletBlocksNonAdminUser() throws Exception {
        Map<String, Object> attrs = new HashMap<>();
        HttpSession session = mockSession(attrs);

        User regularUser = new User();
        regularUser.setUserId(2);
        regularUser.setName("Rahul");
        regularUser.setEmail("rahul@example.com");
        regularUser.setRole("USER");

        HttpServletRequest loginReq = mockRequest("/stats", session, "{}");
        SessionHelper.createSession(loginReq, regularUser);

        int[] status = new int[1];
        StringWriter body = new StringWriter();
        new AdminServlet().doGet(loginReq, mockResponse(status, body));
        assertEquals(403, status[0]);
        assertTrue(body.toString().contains("Administrator privileges required"));

        // Also block POST modifications
        int[] postStatus = new int[1];
        StringWriter postBody = new StringWriter();
        new AdminServlet().doPost(mockRequest("/trains/add", session, "{}"), mockResponse(postStatus, postBody));
        assertEquals(403, postStatus[0]);
    }

    @Test
    public void testAdminServletBlocksUnauthenticatedRequest() throws Exception {
        int[] status = new int[1];
        StringWriter body = new StringWriter();
        new AdminServlet().doGet(mockRequest("/stats", null, null), mockResponse(status, body));
        assertEquals(401, status[0]);
    }

    @Test
    public void testAdminLoginRejectsEmptyCredentials() throws Exception {
        int[] status = new int[1];
        StringWriter body = new StringWriter();
        new AdminAuthServlet().doPost(mockRequest("", null, "{\"email\":\"\",\"password\":\"\"}"), mockResponse(status, body));
        assertEquals(400, status[0]);
    }

    @Test
    public void testStationTrainAndScheduleDtosCarryAdminFields() {
        Station st = new Station(1, "SBC", "KSR Bengaluru City Junction", "Bengaluru", "Karnataka");
        assertEquals("Karnataka", st.getState());

        Train tr = new Train(1, "12007", "Mysuru Shatabdi", "Shatabdi", true);
        tr.setSourceCode("MAS");
        tr.setDestinationCode("MYS");
        tr.setTotalSeats(20);
        assertEquals("MAS", tr.getSourceCode());
        assertEquals(20, tr.getTotalSeats());

        Schedule sc = new Schedule();
        sc.setScheduleId(1);
        sc.setAvailableSeats(18);
        sc.setTotalSeats(20);
        assertEquals(18, sc.getAvailableSeats());
    }
}
