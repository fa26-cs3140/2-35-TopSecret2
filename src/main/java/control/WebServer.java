package control;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import view.HTMLUtils;
import view.WebView;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Week-2 web server: the browser's adapter to the controller.
// It listens, routes, identifies the requester from the session
// cookie, and translates controller text back into pages. It
// holds no record logic, menu logic, admin gating, or audit
// logic: the controller already decided all of that, and the
// server only shows what the controller returned. The web is
// create, edit, and message routes in HW7, admin-gated by
// the controller. HW8 adds a search route and portrait upload
// and serving. Sessions live in the shared SessionManager:
// a random UUID minted at login, never derived from the
// username, one login = one token. The cookie has
// Max-Age=1800, re-issued on every authed response, so a
// session stays valid while in use and times out after 30
// minutes inactive, and no Secure flag, because the site
// is plain http on localhost and a Secure cookie would
// never be sent.
// One private method per route; start() only creates the
// server and registers the routes.
public class WebServer {
    private final ControllerInterface controller;
    private final SessionManager sessionManager;
    private final int port;
    private HttpServer server;
    private final WebView view = new WebView();

    // The login form is the server's own gate page, plain
    // HTML, no CSS, no JavaScript.
    private static final String FORM_FRAGMENT = "<form method=\"post\" action=\"/login\">"
            + "Username: <input name=\"username\"><br>"
            + "Password: <input type=\"password\" name=\"password\"><br>"
            + "<input type=\"submit\" value=\"Login\"></form>";
    private static final String LOGIN_PAGE = "<html><head><title>Login</title></head><body>"
            + FORM_FRAGMENT + "</body></html>";

    // Portraits (HW8 (i)): uploaded files live under
    // portraits/ as <agentID>.<ext>, never the uploaded
    // filename. Only jpg, png, and gif, 2 MB max.
    private static final String PORTRAIT_DIR = "portraits";
    private static final long MAX_PORTRAIT_BYTES = 2 * 1024 * 1024;

    public WebServer(ControllerInterface controller, SessionManager sessionManager, int port) {
        this.controller = controller;
        this.sessionManager = sessionManager;
        this.port = port;
    }

    // The port the server actually listens on. After start()
    // this is the real port (so port 0 picks a free one);
    // before start() it is the configured port.
    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    public void start() throws IOException {
        if (server != null) {
            return;
        }
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(null);
        server.createContext("/", this::handleRoot);
        server.createContext("/login", this::handleLogin);
        server.createContext("/browse", this::handleBrowse);
        server.createContext("/read", this::handleRead);
        server.createContext("/audit", this::handleAudit);
        server.createContext("/logout", this::handleLogout);
        server.createContext("/create", this::handleCreate);
        server.createContext("/edit", this::handleEdit);
        server.createContext("/messages", this::handleMessages);
        server.createContext("/messages/read", this::handleMessagesRead);
        server.createContext("/messages/new", this::handleMessagesNew);
        server.createContext("/search", this::handleSearch);
        server.createContext("/portraits", this::handlePortraits);
        server.createContext("/download", this::handleDownload);
        server.start();
    }

    // Shut the server down. Safe to call before start() and
    // safe to call twice.
    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    // Escape plain controller text for HTML pages.
    private String escape(String text) {
        if (text == null) {
            return "";
        }

        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    // Wrap controller text in a page. Uses WebView when
    // it returns content; until then, plain wrapping, so
    // pages work even while generateHTML is still a stub.
    private String wrapText(String title, String text) {
        return wrapText(title, text, false);
    }

    // The authed pages pass the unread flag through, so the
    // view can show the new-message indicator in the nav.
    private String wrapText(String title, String text, boolean hasUnread) {
        String html = view.generateHTML(title, text, hasUnread);
        if (html == null || html.isEmpty()) {
            // The unread overload is still a stub: the plain
            // view renders a proper page, only the indicator
            // is lost, instead of raw terminal text.
            html = view.generateHTML(title, text);
        }
        if (html == null || html.isEmpty()) {
            html = "<html><head><title>" + escape(title)
                    + "</title></head><body><pre>" + escape(text)
                    + "</pre></body></html>";
        }
        return html;
    }

    // Parse a query string or form body into parameters.
    private Map<String, String> parseForm(String query) {
        Map<String, String> params = new HashMap<>();
        if (query != null) {
            for (String pair : query.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    params.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
                            URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
                }
            }
        }
        return params;
    }

    // The session token from the Cookie header, or null.
    private String sessionToken(HttpExchange exchange) {
        String cookies = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookies != null) {
            for (String part : cookies.split(";")) {
                part = part.trim();
                if (part.startsWith("session=")) {
                    return part.substring("session=".length());
                }
            }
        }
        return null;
    }

    // Who this token belongs to, or null when logged out.
    // The guard runs before any controller call, so an
    // unauthenticated request never touches the controller.
    private String sessionUser(String token) {
        return token == null ? null : sessionManager.validate(token);
    }

    // Send a 200 page. A failed send means the client went
    // away, so there is nothing left to do.
    private void sendPage(HttpExchange exchange, String page) {
        try {
            byte[] bytes = page.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.getResponseBody().close();
        } catch (IOException ignored) {
        }
    }

    // Send a 200 JSON body. A failed send means the client
    // went away, so there is nothing left to do.
    private void sendJson(HttpExchange exchange, String json, String token) {
        try {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            if (token != null) {
                exchange.getResponseHeaders().set("Set-Cookie", "session=" + token + "; Path=/; HttpOnly; Max-Age=1800");
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.getResponseBody().close();
        } catch (IOException ignored) {
        }
    }

    // Send a 200 page and re-issue the session cookie, so
    // the 30 minutes slide while the session is in use.
    private void sendPage(HttpExchange exchange, String page, String token) {
        if (token != null) {
            exchange.getResponseHeaders().set("Set-Cookie", "session=" + token + "; Path=/; HttpOnly; Max-Age=1800");
        }
        sendPage(exchange, page);
    }

    // A create or edit form from the controller's fields.
    // A field with options becomes a dropdown; the rest
    // become inputs of their type, prefilled with the value.
    private String formHtml(String action, String type, int id, List<ControllerInterface.FormField> fields) {
        StringBuilder form = new StringBuilder();
        form.append("<form method=\"post\" action=\"").append(action).append("\">");
        form.append("<input type=\"hidden\" name=\"type\" value=\"").append(escape(type)).append("\">");
        if (id != 0) {
            form.append("<input type=\"hidden\" name=\"id\" value=\"").append(id).append("\">");
        }
        for (ControllerInterface.FormField field : fields) {
            form.append(escape(field.label())).append(": ");
            if (!field.options().isEmpty()) {
                form.append("<select name=\"").append(escape(field.field())).append("\">");
                for (String option : field.options()) {
                    int sep = option.indexOf(" : ");
                    String value = sep < 0 ? option : option.substring(0, sep);
                    String label = sep < 0 ? option : option.substring(sep + 3);
                    form.append("<option value=\"").append(escape(value)).append("\"");
                    if (value.equals(field.value())) {
                        form.append(" selected");
                    }
                    form.append(">").append(escape(label)).append("</option>");
                }
                form.append("</select>");
            } else {
                form.append("<input type=\"").append(escape(field.type())).append("\" name=\"")
                        .append(escape(field.field())).append("\" value=\"").append(escape(field.value())).append("\">");
            }
            form.append("<br>");
        }
        form.append("<input type=\"submit\" value=\"Save\"></form>");
        return form.toString();
    }

    // Root: the main menu when logged in, the login form
    // otherwise. This context also catches unknown paths,
    // which get an error page, never a crash.
    private void handleRoot(HttpExchange exchange) throws IOException {
        if (!exchange.getRequestURI().getPath().equals("/")) {
            sendPage(exchange, wrapText("Error", "Unknown page."));
            return;
        }
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
        } else {
            boolean hasUnread = controller.hasUnreadMessages(username);
            sendPage(exchange, wrapText("Main menu", controller.showMainMenu(username), hasUnread), token);
        }
    }

    // Login: GET shows the form, POST checks credentials.
    // Success sets the session cookie and redirects home;
    // failure shows the error with the form again, and sets
    // no cookie.
    private void handleLogin(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        String lengthHeader = exchange.getRequestHeaders().getFirst("Content-Length");
        if (lengthHeader != null) {
            try {
                if (Integer.parseInt(lengthHeader) > 8192) {
                    sendPage(exchange, wrapText("Error", "Request too large."));
                    return;
                }
            } catch (NumberFormatException ignored) {
                // No usable length: read the body as before.
            }
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseForm(body);
        String username = params.get("username");
        String password = params.get("password");
        if (username != null && password != null && controller.verifyLogin(username, password)) {
            String token = sessionManager.createSession(username);
            exchange.getResponseHeaders().set("Location", "/");
            exchange.getResponseHeaders().set("Set-Cookie", "session=" + token + "; Path=/; HttpOnly; Max-Age=1800");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        } else {
            String page = "<html><head><title>Login</title></head><body>"
                    + "<p>Invalid username or password.</p>"
                    + FORM_FRAGMENT + "</body></html>";
            sendPage(exchange, page);
        }
    }

    // Browse: the record list for one type.
    private void handleBrowse(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        String type = parseForm(exchange.getRequestURI().getRawQuery()).getOrDefault("type", "");
        sendPage(exchange, wrapText("Browse: " + type, controller.listEntries(username, type), hasUnread), token);
    }

    // The controller's not-found answers for a read: "Invalid
    // option" and the "No ... found with this id" lines. Any
    // other text is a record, even one that starts with "No ".
    private boolean isReadNotFound(String text) {
        return text.equals("Invalid option")
                || text.startsWith("No brief found")
                || text.startsWith("No agent found")
                || text.startsWith("No facility found")
                || text.startsWith("No mission found")
                || text.startsWith("No country found");
    }

    // Read: one full record.
    private void handleRead(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
        String type = params.getOrDefault("type", "");
        int id;
        try {
            id = Integer.parseInt(params.getOrDefault("id", ""));
        } catch (NumberFormatException e) {
            sendPage(exchange, wrapText("Read", "Invalid option", hasUnread), token);
            return;
        }
        String text = controller.readEntry(username, type, id);
        boolean found = !isReadNotFound(text);
        String page = null;
        if (found) {
            page = view.readView(type, id, text, hasUnread);
            if (page == null || page.isEmpty()) {
                page = view.readView(type, id, text);
            }
        }
        if (page == null || page.isEmpty()) {
            page = wrapText("Read: " + type, text, hasUnread);
        }
        sendPage(exchange, page, token);
    }

    // Audit: the audit log, admin-gated by the controller.
    // With no query params the plain log is shown; user and
    // sort params filter and sort it through the overload.
    // The page always carries the filter form.
    private void handleAudit(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
        String text;
        if (params.containsKey("user") || params.containsKey("sort")) {
            text = controller.reviewAuditLog(username, params.get("user"), params.get("sort"));
        } else {
            text = controller.reviewAuditLog(username);
        }
        String page = wrapText("Audit log", text, hasUnread);
        if (page.contains("</body>")) {
            page = page.replace("</body>", AUDIT_FILTER_FORM + "</body>");
        } else {
            page = page + AUDIT_FILTER_FORM;
        }
        sendPage(exchange, page, token);
    }

    // The audit filter form: a username to filter by, and
    // newest or oldest first. Plain GET, no JavaScript.
    private static final String AUDIT_FILTER_FORM = "<form method=\"get\" action=\"/audit\">"
            + "<label>Username <input type=\"text\" name=\"user\"></label>"
            + "<label>Sort <select name=\"sort\">"
            + "<option value=\"desc\">Newest first</option>"
            + "<option value=\"asc\">Oldest first</option>"
            + "</select></label>"
            + "<button type=\"submit\">Filter</button>"
            + "</form>";

    // Logout: drop the session and expire the cookie, then
    // back to the login form.
    private void handleLogout(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        if (token != null) {
            sessionManager.revokeSession(token);
        }
        exchange.getResponseHeaders().set("Location", "/");
        exchange.getResponseHeaders().set("Set-Cookie", "session=; Max-Age=0; Path=/");
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    // Create: empty form for a new record, admin only.
    // GET shows the form built from the controller's fields;
    // POST sends the field values back in field order and
    // redirects to the browse list.
    private void handleCreate(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
            String type = params.getOrDefault("type", "");
            List<ControllerInterface.FormField> fields = controller.getFormFields(username, type, 0);
            if (fields.isEmpty()) {
                sendPage(exchange, wrapText("Create: " + type, controller.isAdmin(username) ? "Invalid option" : "Not allowed", hasUnread), token);
                return;
            }
            // (c): a mission link prefills the mission on the
            // add-brief form, only when the mission is one of
            // the dropdown options.
            fields = prefillMission(fields, params.get("missionID"));
            sendPage(exchange, HTMLUtils.createPage("Create: " + type, formHtml("/create", type, 0, fields) + HTMLUtils.createBackLink(), hasUnread), token);
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseForm(body);
        String type = params.getOrDefault("type", "");
        List<ControllerInterface.FormField> fields = controller.getFormFields(username, type, 0);
        List<String> values = new ArrayList<>();
        for (ControllerInterface.FormField field : fields) {
            values.add(params.getOrDefault(field.field(), ""));
        }
        String result;
        try {
            result = controller.addEntry(username, type, values);
        } catch (RuntimeException e) {
            result = e.getMessage();
        }
        if (result == null || "Not allowed".equals(result) || "Invalid option".equals(result)
                || "Not enough fields".equals(result) || result.startsWith("No ")) {
            sendPage(exchange, wrapText("Create: " + type, result == null ? "Something went wrong." : result, hasUnread), token);
            return;
        }
        exchange.getResponseHeaders().set("Location", "/browse?type=" + type);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    // Edit: prefilled form, admin only. POST redirects to
    // the record's read page.
    private void handleEdit(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
            String type = params.getOrDefault("type", "");
            int id;
            try {
                id = Integer.parseInt(params.getOrDefault("id", ""));
            } catch (NumberFormatException e) {
                sendPage(exchange, wrapText("Edit", "Invalid option", hasUnread), token);
                return;
            }
            List<ControllerInterface.FormField> fields = controller.getFormFields(username, type, id);
            if (fields.isEmpty()) {
                sendPage(exchange, wrapText("Edit: " + type, controller.isAdmin(username) ? "Invalid option" : "Not allowed", hasUnread), token);
                return;
            }
            sendPage(exchange, HTMLUtils.createPage("Edit: " + type, formHtml("/edit", type, id, fields) + HTMLUtils.createBackLink(), hasUnread), token);
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseForm(body);
        String type = params.getOrDefault("type", "");
        int id;
        try {
            id = Integer.parseInt(params.getOrDefault("id", "0"));
        } catch (NumberFormatException e) {
            sendPage(exchange, wrapText("Edit", "Invalid option", hasUnread), token);
            return;
        }
        List<ControllerInterface.FormField> fields = controller.getFormFields(username, type, id);
        List<String> values = new ArrayList<>();
        for (ControllerInterface.FormField field : fields) {
            values.add(params.getOrDefault(field.field(), ""));
        }
        String result;
        try {
            result = controller.editEntry(username, type, id, values);
        } catch (RuntimeException e) {
            result = e.getMessage();
        }
        if (result == null || "Not allowed".equals(result) || "Invalid option".equals(result)
                || "Not enough fields".equals(result) || result.startsWith("No ")) {
            sendPage(exchange, wrapText("Edit: " + type, result == null ? "Something went wrong." : result, hasUnread), token);
            return;
        }
        exchange.getResponseHeaders().set("Location", "/read?type=" + type + "&id=" + id);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    // Messages: the list, a form to read one by id, and a
    // link to send a new one. Any logged-in user.
    private void handleMessages(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        String page = HTMLUtils.createPage("Messages",
                HTMLUtils.createTextBlock(controller.listMessages(username))
                        + HTMLUtils.createIDForm("/messages/read", "Message ID:")
                        + HTMLUtils.createLink("/messages/new", "Send a message")
                        + HTMLUtils.createBackLink(), hasUnread);
        sendPage(exchange, page, token);
    }

    // Read one message by id. Reading marks it read.
    private void handleMessagesRead(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
        int id;
        try {
            id = Integer.parseInt(params.getOrDefault("id", ""));
        } catch (NumberFormatException e) {
            sendPage(exchange, wrapText("Messages", "Invalid option", hasUnread), token);
            return;
        }
        sendPage(exchange, wrapText("Messages", controller.readMessage(username, id), hasUnread), token);
    }

    // Send a message: GET shows the form, with the agent
    // dropdown from the controller's agent list; POST sends
    // it and redirects back to the list.
    private void handleMessagesNew(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            StringBuilder form = new StringBuilder("<form method=\"post\" action=\"/messages/new\">Agent: <select name=\"agentName\">");
            for (String line : controller.listEntries(username, "agents").split("\n")) {
                int sep = line.indexOf(" : ");
                if (sep < 0) {
                    continue;
                }
                String name = line.substring(sep + 3);
                form.append("<option value=\"").append(escape(name)).append("\">").append(escape(name)).append("</option>");
            }
            form.append("</select><br>Message: <input name=\"message\"><br><input type=\"submit\" value=\"Send\"></form>");
            sendPage(exchange, HTMLUtils.createPage("Send a message", form.toString() + HTMLUtils.createBackLink(), hasUnread), token);
            return;
        }
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> params = parseForm(body);
        String result;
        try {
            result = controller.sendMessage(username, params.getOrDefault("agentName", ""), params.getOrDefault("message", ""));
        } catch (RuntimeException e) {
            result = e.getMessage();
        }
        if (result != null && result.startsWith("Message sent to ")) {
            exchange.getResponseHeaders().set("Location", "/messages");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
            return;
        }
        sendPage(exchange, wrapText("Send a message", result == null ? "Something went wrong." : result, hasUnread), token);
    }

    // Search: the search box when no query is given, the
    // results otherwise. Any logged-in user.
    private void handleSearch(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
        String query = params.get("q");
        if (query == null || query.isBlank()) {
            String form = "<form method=\"get\" action=\"/search\">Search: <input name=\"q\"><br>"
                    + "<input type=\"submit\" value=\"Search\"></form>";
            sendPage(exchange, HTMLUtils.createPage("Search", form + HTMLUtils.createBackLink(), hasUnread), token);
            return;
        }
        sendPage(exchange, wrapText("Search", controller.searchEntries(username, query), hasUnread), token);
    }

    // Download (HW8 (f)): a mission's briefs as JSON.
    // Login required, like the other handlers. Only
    // type=missions is served; a bad type, a bad id, or
    // a missing mission gets an error page, never a crash.
    private void handleDownload(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        Map<String, String> params = parseForm(exchange.getRequestURI().getRawQuery());
        String type = params.getOrDefault("type", "");
        int id;
        try {
            id = Integer.parseInt(params.getOrDefault("id", ""));
        } catch (NumberFormatException e) {
            sendPage(exchange, wrapText("Download", "Unknown page.", hasUnread), token);
            return;
        }
        if (!"missions".equals(type)) {
            sendPage(exchange, wrapText("Download", "Unknown page.", hasUnread), token);
            return;
        }
        String json = controller.downloadBriefsJson(username, id);
        if ("No mission found with this id".equals(json)) {
            sendPage(exchange, wrapText("Download", "Unknown page.", hasUnread), token);
            return;
        }
        sendJson(exchange, json, token);
    }

    // (c): prefill the mission on an add-brief form. The
    // mission is only prefilled when it is one of the
    // dropdown options; any other value is ignored.
    private List<ControllerInterface.FormField> prefillMission(List<ControllerInterface.FormField> fields, String missionID) {
        if (missionID == null) {
            return fields;
        }
        List<ControllerInterface.FormField> out = new ArrayList<>();
        for (ControllerInterface.FormField field : fields) {
            if ("missionID".equals(field.field())) {
                boolean known = false;
                for (String option : field.options()) {
                    if (option.startsWith(missionID + " : ")) {
                        known = true;
                        break;
                    }
                }
                out.add(known ? new ControllerInterface.FormField(field.field(), field.label(), missionID, field.type(), field.options()) : field);
            } else {
                out.add(field);
            }
        }
        return out;
    }

    // Portraits (HW8 (i)): GET serves a saved portrait,
    // POST uploads one. Upload is admin only.
    private void handlePortraits(HttpExchange exchange) throws IOException {
        String token = sessionToken(exchange);
        String username = sessionUser(token);
        if (username == null) {
            sendPage(exchange, LOGIN_PAGE);
            return;
        }
        boolean hasUnread = controller.hasUnreadMessages(username);
        if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            servePortrait(exchange, token);
            return;
        }
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        if (!controller.isAdmin(username)) {
            sendPage(exchange, wrapText("Portraits", "Not allowed", hasUnread), token);
            return;
        }
        String lengthHeader = exchange.getRequestHeaders().getFirst("Content-Length");
        if (lengthHeader != null) {
            try {
                if (Long.parseLong(lengthHeader) > MAX_PORTRAIT_BYTES + 8192) {
                    sendPage(exchange, wrapText("Portraits", "Request too large.", hasUnread), token);
                    return;
                }
            } catch (NumberFormatException ignored) {
                // No usable length: read the body as before.
            }
        }
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.startsWith("multipart/form-data")) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        int boundaryAt = contentType.indexOf("boundary=");
        if (boundaryAt < 0) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        String boundary = contentType.substring(boundaryAt + "boundary=".length()).trim();
        if (boundary.startsWith("\"") && boundary.endsWith("\"") && boundary.length() > 1) {
            boundary = boundary.substring(1, boundary.length() - 1);
        }
        byte[] body = exchange.getRequestBody().readAllBytes();
        Map<String, MultipartPart> parts = parseMultipart(body, boundary);
        MultipartPart file = parts.get("portrait");
        MultipartPart agent = parts.get("agentID");
        if (file == null || agent == null || agent.text == null || agent.text.isBlank()) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        int agentID;
        try {
            agentID = Integer.parseInt(agent.text.trim());
        } catch (NumberFormatException e) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        String ext = portraitExtension(file.contentType);
        if (ext == null || file.bytes == null || file.bytes.length == 0 || file.bytes.length > MAX_PORTRAIT_BYTES) {
            sendPage(exchange, wrapText("Portraits", "Invalid option", hasUnread), token);
            return;
        }
        try {
            Files.createDirectories(Paths.get(PORTRAIT_DIR));
            Files.write(Paths.get(PORTRAIT_DIR, agentID + ext), file.bytes);
        } catch (IOException e) {
            sendPage(exchange, wrapText("Portraits", "Something went wrong.", hasUnread), token);
            return;
        }
        exchange.getResponseHeaders().set("Location", "/read?type=agents&id=" + agentID);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    // Serve a saved portrait. Only <agentID>.<ext> names
    // are served, so no other path on disk can be reached.
    private void servePortrait(HttpExchange exchange, String token) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (!path.startsWith("/portraits/")) {
            sendPage(exchange, wrapText("Portraits", "Unknown page."));
            return;
        }
        String name = path.substring("/portraits/".length());
        String contentType = portraitContentType(name);
        if (contentType == null) {
            sendPage(exchange, wrapText("Portraits", "Unknown page."));
            return;
        }
        Path file = Paths.get(PORTRAIT_DIR, name);
        if (!Files.isRegularFile(file)) {
            sendPage(exchange, wrapText("Portraits", "Unknown page."));
            return;
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (token != null) {
                exchange.getResponseHeaders().set("Set-Cookie", "session=" + token + "; Path=/; HttpOnly; Max-Age=1800");
            }
            exchange.getResponseHeaders().set("Content-Type", contentType);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.getResponseBody().close();
        } catch (IOException ignored) {
        }
    }

    // The content type for a portrait filename, or null when
    // the name is not <agentID>.<ext> with an extension we
    // serve.
    private String portraitContentType(String name) {
        if (name.endsWith(".jpg")) {
            return name.substring(0, name.length() - 4).matches("\\d+") ? "image/jpeg" : null;
        }
        if (name.endsWith(".png")) {
            return name.substring(0, name.length() - 4).matches("\\d+") ? "image/png" : null;
        }
        if (name.endsWith(".gif")) {
            return name.substring(0, name.length() - 4).matches("\\d+") ? "image/gif" : null;
        }
        return null;
    }

    // The file extension for an uploaded portrait's content
    // type, or null when the type is not an image we take.
    private String portraitExtension(String contentType) {
        if (contentType == null) {
            return null;
        }
        int semi = contentType.indexOf(';');
        String type = (semi < 0 ? contentType : contentType.substring(0, semi)).trim();
        if ("image/jpeg".equals(type)) {
            return ".jpg";
        }
        if ("image/png".equals(type)) {
            return ".png";
        }
        if ("image/gif".equals(type)) {
            return ".gif";
        }
        return null;
    }

    // One part of a multipart body: a text field or a file.
    private static class MultipartPart {
        final String text;
        final String contentType;
        final byte[] bytes;

        MultipartPart(String text, String contentType, byte[] bytes) {
            this.text = text;
            this.contentType = contentType;
            this.bytes = bytes;
        }
    }

    // Split a multipart body on its boundary into named parts.
    // A part with a filename is a file (bytes + content type);
    // any other part is a text field.
    private Map<String, MultipartPart> parseMultipart(byte[] body, String boundary) {
        Map<String, MultipartPart> parts = new HashMap<>();
        byte[] delim = ("--" + boundary).getBytes(StandardCharsets.UTF_8);
        int at = indexOf(body, delim, 0);
        while (at >= 0) {
            int start = at + delim.length;
            // The closing delimiter ends with --.
            if (start + 2 <= body.length && body[start] == '-' && body[start + 1] == '-') {
                break;
            }
            // Skip the CRLF after the delimiter.
            if (start + 2 <= body.length && body[start] == '\r' && body[start + 1] == '\n') {
                start += 2;
            } else if (start < body.length && body[start] == '\n') {
                start += 1;
            }
            int next = indexOf(body, delim, start);
            if (next < 0) {
                break;
            }
            int end = next;
            // Drop the CRLF before the next delimiter.
            if (end - 2 >= start && body[end - 2] == '\r' && body[end - 1] == '\n') {
                end -= 2;
            } else if (end - 1 >= start && body[end - 1] == '\n') {
                end -= 1;
            }
            parsePart(body, start, end, parts);
            at = next;
        }
        return parts;
    }

    private void parsePart(byte[] body, int start, int end, Map<String, MultipartPart> parts) {
        byte[] sep = "\r\n\r\n".getBytes(StandardCharsets.UTF_8);
        int headerEnd = indexOf(body, sep, start);
        if (headerEnd < 0 || headerEnd > end) {
            return;
        }
        String headers = new String(body, start, headerEnd - start, StandardCharsets.UTF_8);
        String name = null;
        String filename = null;
        String contentType = null;
        for (String line : headers.split("\r\n")) {
            String lower = line.toLowerCase();
            if (lower.startsWith("content-disposition:")) {
                name = headerParam(line, "name");
                filename = headerParam(line, "filename");
            } else if (lower.startsWith("content-type:")) {
                contentType = line.substring("content-type:".length()).trim();
            }
        }
        if (name == null) {
            return;
        }
        int contentStart = headerEnd + sep.length;
        if (filename != null) {
            byte[] bytes = Arrays.copyOfRange(body, contentStart, end);
            parts.put(name, new MultipartPart(null, contentType, bytes));
        } else {
            String text = new String(body, contentStart, end - contentStart, StandardCharsets.UTF_8);
            parts.put(name, new MultipartPart(text, contentType, null));
        }
    }

    // The value of a quoted parameter (name="...") in a header line.
    private String headerParam(String line, String param) {
        String key = param + "=\"";
        int at = line.indexOf(key);
        if (at < 0) {
            return null;
        }
        int start = at + key.length();
        int end = line.indexOf('"', start);
        return end < 0 ? null : line.substring(start, end);
    }

    // The first index of needle in haystack from from, or -1.
    private int indexOf(byte[] haystack, byte[] needle, int from) {
        outer:
        for (int i = from; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
