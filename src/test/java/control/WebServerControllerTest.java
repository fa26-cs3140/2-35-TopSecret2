package control;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

// Integration tests: a real WebServer on an ephemeral port
// (port 0, so tests never clash with the real 3002), a
// Mockito-mocked ControllerInterface, and a real HttpClient.
// No browser needed. The mocked controller lets these tests
// prove routing, cookies, and gating.
// Run: .\gradlew test --tests "control.WebServerControllerTest" --console=plain
public class WebServerControllerTest {
    private ControllerInterface controller;
    private SessionManager sessions;
    private WebServer server;
    private HttpClient client;
    private String base;

    @BeforeEach
    void setUp() throws Exception {
        controller = mock(ControllerInterface.class);
        sessions = new SessionManager(Clock.systemUTC());
        server = new WebServer(controller, sessions, 0);
        server.start();
        base = "http://localhost:" + server.getPort();
        client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    // Logs in through the mocked controller and returns the raw
    // session cookie value, e.g. "session=<token>". Also asserts
    // the login contract: a 302, a session cookie with
    // Max-Age=1800, and no Expires attribute.
    private String loginAndGetCookie() throws Exception {
        when(controller.verifyLogin("alice", "Pass123")).thenReturn(true);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=alice&password=Pass123"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, response.statusCode());
        String setCookie = response.headers().firstValue("Set-Cookie").orElse("");
        assertTrue(setCookie.contains("session="));
        assertTrue(setCookie.contains("Max-Age=1800"));
        assertFalse(setCookie.contains("Expires="));
        return setCookie.split(";")[0].trim();
    }

    private String loginAsBossAndGetCookie() throws Exception {
        when(controller.verifyLogin(anyString(), anyString())).thenReturn(true);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=boss&password=<redacted>"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, response.statusCode());
        String setCookie = response.headers().firstValue("Set-Cookie").orElse("");
        assertTrue(setCookie.contains("session="));
        return setCookie.split(";")[0].trim();
    }

    @Test
    void unauthenticatedRootShowsLoginForm() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
    }

    @Test
    void invalidLoginShowsErrorWithoutCookie() throws Exception {
        // Mockito's default is false, so no stubbing: bad
        // credentials fail on their own.
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=alice&password=Wrong"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Invalid username or password."));
        assertTrue(response.headers().firstValue("Set-Cookie").isEmpty());
    }

    @Test
    void validLoginSetsSessionCookie() throws Exception {
        loginAndGetCookie();
    }

    @Test
    void authenticatedBrowseCallsController() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.listEntries("alice", "briefs")).thenReturn("1 : Title");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/browse?type=briefs"))
                .header("Cookie", cookie)
                .GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("1 : Title"));
        verify(controller).listEntries("alice", "briefs");
    }

    @Test
    void browseWithoutCookieShowsLoginForm() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/browse?type=briefs")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("<form"));
        verifyNoInteractions(controller);
    }

    @Test
    void unknownPathReturnsErrorPageNotCrash() throws Exception {
        String cookie = loginAndGetCookie();
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/nope"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Unknown page."));
    }

    @Test
    void logoutClearsSession() throws Exception {
        String cookie = loginAndGetCookie();
        client.send(HttpRequest.newBuilder().uri(URI.create(base + "/logout"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/browse?type=briefs"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("<form"));
    }

    @Test
    void auditRouteCallsController() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.reviewAuditLog("alice")).thenReturn("2026-10-29 : alice : read : briefs 1");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/audit"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("2026-10-29 : alice : read : briefs 1"));
        verify(controller).reviewAuditLog("alice");
    }

    @Test
    void auditRouteWithParamsCallsFilteredOverload() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.reviewAuditLog("alice", "boss", "asc"))
                .thenReturn("2026-10-29 : boss : read : briefs 1");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/audit?user=boss&sort=asc"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("2026-10-29 : boss : read : briefs 1"));
        assertTrue(response.body().contains("<form"));
        assertTrue(response.body().contains("name=\"user\""));
        assertTrue(response.body().contains("name=\"sort\""));
        assertTrue(response.body().contains("Newest first"));
        assertTrue(response.body().contains("Oldest first"));
        verify(controller).reviewAuditLog("alice", "boss", "asc");
        verify(controller, never()).reviewAuditLog("alice");
    }

    @Test
    void auditRouteWithoutParamsDoesNotCallFilteredOverload() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.reviewAuditLog("alice")).thenReturn("2026-10-29 : alice : read : briefs 1");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/audit"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
        verify(controller).reviewAuditLog("alice");
        verify(controller, never()).reviewAuditLog(anyString(), anyString(), anyString());
    }

    @Test
    void auditRouteRequiresLogin() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/audit?user=boss&sort=asc")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Login"));
        verifyNoInteractions(controller);
    }

    @Test
    void createRouteNonAdminShowsNotAllowed() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.getFormFields("alice", "briefs", 0)).thenReturn(List.of());
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/create?type=briefs"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Not allowed"));
        verify(controller).getFormFields("alice", "briefs", 0);
    }

    @Test
    void createRouteAdminShowsFormFields() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 0)).thenReturn(List.of(
                new ControllerInterface.FormField("title", "Title", "", "text", List.of())));
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/create?type=briefs"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
        assertTrue(response.body().contains("Title"));
        verify(controller).getFormFields("boss", "briefs", 0);
    }

    @Test
    void createPostAdminRedirects() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 0)).thenReturn(List.of(
                new ControllerInterface.FormField("missionID", "Mission ID", "", "number", List.of("1 : Op")),
                new ControllerInterface.FormField("title", "Brief title", "", "text", List.of()),
                new ControllerInterface.FormField("date", "Date", "", "date", List.of()),
                new ControllerInterface.FormField("content", "Brief content", "", "text", List.of())));
        when(controller.addEntry("boss", "briefs", List.of("1", "Title", "2026-01-01", "Content")))
                .thenReturn("1 : Title");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/create"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.ofString("type=briefs&missionID=1&title=Title&date=2026-01-01&content=Content"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, response.statusCode());
        assertEquals("/browse?type=briefs", response.headers().firstValue("Location").orElse(""));
        verify(controller).addEntry("boss", "briefs", List.of("1", "Title", "2026-01-01", "Content"));
    }

    @Test
    void createPostNonAdminShowsNotAllowed() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.getFormFields("alice", "briefs", 0)).thenReturn(List.of());
        when(controller.addEntry("alice", "briefs", List.of())).thenReturn("Not allowed");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/create"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.ofString("type=briefs&title=Title"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Not allowed"));
        verify(controller).addEntry("alice", "briefs", List.of());
    }

    @Test
    void editRouteAdminShowsFormFields() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 1)).thenReturn(List.of(
                new ControllerInterface.FormField("title", "Title", "Old title", "text", List.of())));
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/edit?type=briefs&id=1"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
        assertTrue(response.body().contains("Old title"));
        verify(controller).getFormFields("boss", "briefs", 1);
    }

    @Test
    void editRouteNonAdminShowsNotAllowed() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.getFormFields("alice", "briefs", 1)).thenReturn(List.of());
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/edit?type=briefs&id=1"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Not allowed"));
        verify(controller).getFormFields("alice", "briefs", 1);
    }

    @Test
    void editPostAdminRedirects() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 1)).thenReturn(List.of(
                new ControllerInterface.FormField("missionID", "Mission ID", "1", "number", List.of("1 : Op")),
                new ControllerInterface.FormField("title", "Brief title", "Old title", "text", List.of()),
                new ControllerInterface.FormField("date", "Date", "2026-01-01", "date", List.of()),
                new ControllerInterface.FormField("content", "Brief content", "Content", "text", List.of())));
        when(controller.editEntry("boss", "briefs", 1, List.of("1", "New title", "2026-01-01", "Content")))
                .thenReturn("1 : New title");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/edit"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.ofString("type=briefs&id=1&missionID=1&title=New title&date=2026-01-01&content=Content"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, response.statusCode());
        assertEquals("/read?type=briefs&id=1", response.headers().firstValue("Location").orElse(""));
        verify(controller).editEntry("boss", "briefs", 1, List.of("1", "New title", "2026-01-01", "Content"));
    }

    @Test
    void messagesRouteListsMessages() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.listMessages("alice")).thenReturn("No messages");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/messages"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("No messages"));
        verify(controller).listMessages("alice");
    }

    @Test
    void messagesRouteRequiresLogin() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/messages")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("<form"));
        verifyNoInteractions(controller);
    }

    @Test
    void messagesReadRouteShowsMessage() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.readMessage("alice", 3)).thenReturn("3 : Hello");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/messages/read?id=3"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("3 : Hello"));
        verify(controller).readMessage("alice", 3);
    }

    @Test
    void messagesNewRouteShowsForm() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.listEntries("alice", "agents")).thenReturn("1 : Ghost");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/messages/new"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
        assertTrue(response.body().contains("Ghost"));
        verify(controller).listEntries("alice", "agents");
    }

    @Test
    void messagesNewPostRedirects() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.sendMessage("alice", "Ghost", "Hello")).thenReturn("Message sent to Ghost");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/messages/new"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.ofString("agentName=Ghost&message=Hello"))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(302, response.statusCode());
        assertEquals("/messages", response.headers().firstValue("Location").orElse(""));
        verify(controller).sendMessage("alice", "Ghost", "Hello");
    }

    @Test
    void authedResponseReissuesCookie() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.listEntries("alice", "briefs")).thenReturn("1 : Title");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/browse?type=briefs"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Set-Cookie").orElse("").contains("Max-Age=1800"));
    }

    // Four PNG magic bytes: the server checks the content
    // type, not the image, so these stand in for a file.
    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 'P', 'N', 'G'};

    // A multipart body with an agentID text field and one
    // portrait file part, for the upload tests.
    private byte[] multipartBody(String boundary, byte[] fileBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"agentID\"\r\n\r\n2\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"portrait\"; filename=\"face.png\"\r\nContent-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(fileBytes);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    @Test
    void searchRouteShowsForm() throws Exception {
        String cookie = loginAndGetCookie();
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/search"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<form"));
        verify(controller).hasUnreadMessages("alice");
        verify(controller, never()).searchEntries(anyString(), anyString());
    }

    @Test
    void searchRouteCallsController() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.searchEntries("alice", "Ghost")).thenReturn("briefs 1 : Ghost story");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/search?q=Ghost"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("briefs 1 : Ghost story"));
        verify(controller).searchEntries("alice", "Ghost");
    }

    @Test
    void searchRouteRequiresLogin() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/search?q=Ghost")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("<form"));
        verifyNoInteractions(controller);
    }

    @Test
    void createRoutePrefillsMissionId() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 0)).thenReturn(List.of(
                new ControllerInterface.FormField("missionID", "Mission ID", "", "number", List.of("1 : Op")),
                new ControllerInterface.FormField("title", "Brief title", "", "text", List.of()),
                new ControllerInterface.FormField("date", "Date", "", "date", List.of()),
                new ControllerInterface.FormField("content", "Brief content", "", "text", List.of())));
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/create?type=briefs&missionID=1"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<option value=\"1\" selected>Op</option>"));
        verify(controller).getFormFields("boss", "briefs", 0);
    }

    @Test
    void createRouteIgnoresUnknownMissionId() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.getFormFields("boss", "briefs", 0)).thenReturn(List.of(
                new ControllerInterface.FormField("missionID", "Mission ID", "", "number", List.of("1 : Op")),
                new ControllerInterface.FormField("title", "Brief title", "", "text", List.of()),
                new ControllerInterface.FormField("date", "Date", "", "date", List.of()),
                new ControllerInterface.FormField("content", "Brief content", "", "text", List.of())));
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/create?type=briefs&missionID=99"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<option value=\"1\">Op</option>"));
        verify(controller).getFormFields("boss", "briefs", 0);
    }

    @Test
    void portraitUploadRedirects() throws Exception {
        String cookie = loginAsBossAndGetCookie();
        when(controller.isAdmin("boss")).thenReturn(true);
        String boundary = "----TestBoundary";
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/portraits"))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .header("Cookie", cookie)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody(boundary, PNG_BYTES)))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertEquals(302, response.statusCode());
            assertEquals("/read?type=agents&id=2", response.headers().firstValue("Location").orElse(""));
        } finally {
            Files.deleteIfExists(Path.of("portraits", "2.png"));
        }
    }

    @Test
    void portraitServeReturnsFile() throws Exception {
        String cookie = loginAndGetCookie();
        Files.createDirectories(Path.of("portraits"));
        try {
            Files.write(Path.of("portraits", "2.png"), PNG_BYTES);
            HttpResponse<byte[]> response = client.send(
                    HttpRequest.newBuilder().uri(URI.create(base + "/portraits/2.png"))
                            .header("Cookie", cookie).GET().build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, response.statusCode());
            assertEquals("image/png", response.headers().firstValue("Content-Type").orElse(""));
            assertTrue(Arrays.equals(PNG_BYTES, response.body()));
        } finally {
            Files.deleteIfExists(Path.of("portraits", "2.png"));
        }
    }

    @Test
    void portraitUploadRejectsNonAdmin() throws Exception {
        String cookie = loginAndGetCookie();
        String boundary = "----TestBoundary";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(base + "/portraits"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.ofByteArray(multipartBody(boundary, PNG_BYTES)))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Not allowed"));
    }

    @Test
    void portraitServeRejectsBadName() throws Exception {
        String cookie = loginAndGetCookie();
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/portraits/evil.txt"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Unknown page."));
    }

    @Test
    void indicatorConsultedOnPageLoad() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.hasUnreadMessages("alice")).thenReturn(true);
        when(controller.listEntries("alice", "briefs")).thenReturn("1 : Title");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/browse?type=briefs"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("1 : Title"));
        verify(controller).hasUnreadMessages("alice");
    }

    @Test
    void indicatorConsultedOnRoot() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.hasUnreadMessages("alice")).thenReturn(true);
        when(controller.showMainMenu("alice")).thenReturn("1. Browse briefs\nEnter an option number:");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        // The menu renders as links, so the "1. " prefix is gone.
        assertTrue(response.body().contains("Browse Briefs"));
        verify(controller).hasUnreadMessages("alice");
    }

    @Test
    void readRouteShowsFoundRecord() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.readEntry("alice", "missions", 1)).thenReturn("Title: Op\nStatus: Active");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/read?type=missions&id=1"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        // The record renders as labelled fields, so the field and value are separate.
        assertTrue(response.body().contains("Title:"));
        assertTrue(response.body().contains("Op"));
        verify(controller).readEntry("alice", "missions", 1);
    }

    @Test
    void readRouteShowsNotFoundPage() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.readEntry("alice", "missions", 99)).thenReturn("No mission found with this id");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/read?type=missions&id=99"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("No mission found with this id"));
        verify(controller).readEntry("alice", "missions", 99);
    }

    // HW8 (f): download a mission's briefs as JSON.
    @Test
    void downloadRouteReturnsJsonWhenLoggedIn() throws Exception {
        String cookie = loginAndGetCookie();
        String json = "{\n  \"title\": \"Op\",\n  \"missionID\": \"1\",\n  \"briefs\": [\n  ]\n}";
        when(controller.downloadBriefsJson("alice", 1)).thenReturn(json);
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/download?type=missions&id=1"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").contains("application/json"));
        assertEquals(json, response.body());
        verify(controller).downloadBriefsJson("alice", 1);
    }

    @Test
    void downloadRouteRequiresLogin() throws Exception {
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/download?type=missions&id=1")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertTrue(response.body().contains("<form"));
        verifyNoInteractions(controller);
    }

    @Test
    void downloadRouteUnknownMissionShowsUnknownPage() throws Exception {
        String cookie = loginAndGetCookie();
        when(controller.downloadBriefsJson("alice", 99)).thenReturn("No mission found with this id");
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder().uri(URI.create(base + "/download?type=missions&id=99"))
                        .header("Cookie", cookie).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Unknown page."));
        verify(controller).downloadBriefsJson("alice", 99);
    }
}
