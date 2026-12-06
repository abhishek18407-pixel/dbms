import controller.AuthServlet;
import controller.BookingHistoryController;
import controller.SessionHelper;
import model.User;
import org.junit.Test;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

/**
 * Step 8 Servlet & HttpSession integration tests verifying authentication guards,
 * session lifecycle, logout invalidation, and JSON error/success responses.
 */
public class ServletIntegrationTest {

    private HttpSession createMockSession(AtomicBoolean invalidated) {
        Map<String, Object> attrs = new HashMap<>();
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
                        case "invalidate":
                            invalidated.set(true);
                            attrs.clear();
                            return null;
                        case "setMaxInactiveInterval":
                            return null;
                        default:
                            return null;
                    }
                });
    }

    private HttpServletRequest createMockRequest(String pathInfo, HttpSession session) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    if ("getPathInfo".equals(method.getName())) return pathInfo;
                    if ("getSession".equals(method.getName())) return session;
                    return null;
                });
    }

    private HttpServletResponse createMockResponse(AtomicInteger statusOut, StringWriter bodyOut) {
        PrintWriter writer = new PrintWriter(bodyOut);
        return (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(),
                new Class[]{HttpServletResponse.class},
                (proxy, method, args) -> {
                    if ("setStatus".equals(method.getName())) {
                        statusOut.set((Integer) args[0]);
                        return null;
                    }
                    if ("getWriter".equals(method.getName())) return writer;
                    return null;
                });
    }

    @Test
    public void testSessionCreationAndRoleGuards() throws Exception {
        AtomicBoolean invalidated = new AtomicBoolean(false);
        HttpSession session = createMockSession(invalidated);

        User user = new User();
        user.setUserId(42);
        user.setName("Rahul Sharma");
        user.setEmail("rahul@example.com");
        user.setRole("USER");

        HttpServletRequest req = createMockRequest("/session", session);
        SessionHelper.createSession(req, user);

        assertEquals(Integer.valueOf(42), SessionHelper.getUserId(req));
        assertEquals("USER", SessionHelper.getUserRole(req));
        assertFalse(SessionHelper.isAdmin(req));

        AtomicInteger status = new AtomicInteger();
        StringWriter body = new StringWriter();
        HttpServletResponse resp = createMockResponse(status, body);

        assertFalse("Non-admin user must be blocked from admin endpoints", SessionHelper.requireAdmin(req, resp));
        assertEquals(403, status.get());
        assertTrue(body.toString().contains("Administrator privileges required"));
    }

    @Test
    public void testUnauthenticatedHistoryReturns401() throws Exception {
        BookingHistoryController controller = new BookingHistoryController();
        HttpServletRequest req = createMockRequest("", null);
        AtomicInteger status = new AtomicInteger();
        StringWriter body = new StringWriter();
        HttpServletResponse resp = createMockResponse(status, body);

        controller.doGet(req, resp);
        assertEquals(401, status.get());
        assertTrue(body.toString().contains("Authentication required"));
    }

    @Test
    public void testLogoutInvalidatesSession() throws Exception {
        AtomicBoolean invalidated = new AtomicBoolean(false);
        HttpSession session = createMockSession(invalidated);
        session.setAttribute(SessionHelper.ATTR_USER_ID, 2);

        HttpServletRequest req = createMockRequest("/logout", session);
        AtomicInteger status = new AtomicInteger();
        StringWriter body = new StringWriter();
        HttpServletResponse resp = createMockResponse(status, body);

        new AuthServlet().doPost(req, resp);
        assertTrue("HttpSession must be invalidated on logout", invalidated.get());
        assertEquals(200, status.get());
        assertTrue(body.toString().contains("Logged out successfully"));
    }
}
