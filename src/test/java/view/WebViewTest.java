package view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class WebViewTest {

    @Test
    public void generateHTMLMainMenuTest1() {
        WebView view = new WebView();

        String actual = view.generateHTML("Main menu", "Browse Agents");

        assertTrue(actual.contains("<title>Main Menu</title>"));
        assertTrue(actual.contains("<h1>Main Menu</h1>"));
        assertTrue(actual.contains("/browse?type=agents"));
        assertTrue(actual.contains("Browse Agents"));
    }

    @Test
    public void generateHTMLBrowseTest1() {
        WebView view = new WebView();

        String actual = view.generateHTML("Browse: missions", "Mission ID: 1");

        assertTrue(actual.contains("<title>Browse missions</title>"));
        assertTrue(actual.contains("<h1>Browse missions</h1>"));
        assertTrue(actual.contains("Mission ID: 1"));
        assertTrue(actual.contains("Enter missions ID:"));
    }

    @Test
    public void generateHTMLAuditTest1() {
        WebView view = new WebView();

        String actual = view.generateHTML("Audit log", "User logged in");

        assertTrue(actual.contains("<title>Audit Log</title>"));
        assertTrue(actual.contains("<h1>Audit Log</h1>"));
        assertTrue(actual.contains("User logged in"));
    }

    @Test
    public void generateHTMLDefaultTest1() {
        WebView view = new WebView();

        String actual = view.generateHTML("Custom Page", "Custom content");

        assertTrue(actual.contains("<title>Custom Page</title>"));
        assertTrue(actual.contains("<h1>Custom Page</h1>"));
        assertTrue(actual.contains("Custom content"));
        assertTrue(actual.contains("Back to Main Menu"));
    }

    @Test
    public void generateHTMLNullTest1() {
        WebView view = new WebView();

        String actual = view.generateHTML(null, null);

        assertTrue(actual.contains("<title>TopSecret</title>"));
        assertTrue(actual.contains("<h1>TopSecret</h1>"));
    }

    @Test
    public void mainMenuViewTest1() {
        WebView view = new WebView();

        String actual = view.mainMenuView(
                "Browse Agents\nBrowse Missions\nReview Audit Log"
        );

        assertTrue(actual.contains("Browse Agents"));
        assertTrue(actual.contains("Browse Missions"));
        assertTrue(actual.contains("Review Audit Log"));
        assertTrue(actual.contains("/audit"));
        assertTrue(actual.contains("/logout"));
    }

    @Test
    public void mainMenuViewTest2() {
        WebView view = new WebView();

        String actual = view.mainMenuView("Browse Agents");

        assertTrue(actual.contains("Browse Agents"));
        assertFalse(actual.contains("Review Audit Log"));
        assertTrue(actual.contains("/logout"));
    }

    @Test
    public void mainMenuViewTest3() {
        WebView view = new WebView();

        String actual = view.mainMenuView("Some unknown menu option");

        // Tests fallback behavior.
        assertTrue(actual.contains("Browse Briefs"));
        assertTrue(actual.contains("Browse Agents"));
        assertTrue(actual.contains("Browse Facilities"));
        assertTrue(actual.contains("Browse Missions"));
        assertTrue(actual.contains("Browse Countries"));
        assertTrue(actual.contains("Send or view messages"));
    }

    @Test
    public void mainMenuViewTest4() {
        WebView view = new WebView();

        String actual = view.mainMenuView("Browse Countries");

        assertTrue(actual.contains("Browse Countries"));
        assertTrue(actual.contains("/browse?type=countries"));
        assertTrue(actual.contains("/logout"));
    }

    @Test
    public void browseViewTest1() {
        WebView view = new WebView();

        String actual = view.browseView("agents", "Agent ID: 1");

        assertTrue(actual.contains("<title>Browse agents</title>"));
        assertTrue(actual.contains("<h1>Browse agents</h1>"));
        assertTrue(actual.contains("Agent ID: 1"));
        assertTrue(actual.contains("Read a Record"));
        assertTrue(actual.contains("Enter agents ID:"));
        assertTrue(actual.contains("Back to Main Menu"));
    }

    @Test
    public void auditViewTest1() {
        WebView view = new WebView();

        String actual = view.auditView("User logged in");

        assertTrue(actual.contains("<title>Audit Log</title>"));
        assertTrue(actual.contains("<h1>Audit Log</h1>"));
        assertTrue(actual.contains("User logged in"));
        assertTrue(actual.contains("Back to Main Menu"));
    }

    @Test
    public void generateHTMLShowsIndicatorOnEveryPageTypeTest() {
        WebView view = new WebView();

        assertTrue(view.generateHTML("Main menu", "Browse Agents", true)
                .contains("Unread Messages"));
        assertTrue(view.generateHTML("Browse: agents", "1 : James", true)
                .contains("Unread Messages"));
        assertTrue(view.generateHTML("Read: agents", "Name: James", true)
                .contains("Unread Messages"));
        assertTrue(view.generateHTML("Audit log", "entry", true)
                .contains("Unread Messages"));
    }

    @Test
    public void missionViewLinksToAddBriefWithMissionTest() {
        WebView view = new WebView();

        String actual = view.readView("missions", 7, "Title: Operation Alpha");

        assertTrue(actual.contains("Add Brief"));
        assertTrue(actual.contains("/create?type=briefs&amp;missionID=7"));
    }

    @Test
    public void addBriefLinkOnlyOnMissionPagesTest() {
        WebView view = new WebView();

        assertFalse(view.readView("agents", 7, "Name: James").contains("Add Brief"));
        assertFalse(view.readView("missions", "Title: Operation Alpha").contains("Add Brief"));
    }

    @Test
    public void agentViewHasPortraitUploadFormTest() {
        WebView view = new WebView();

        String actual = view.readView("agents", 5, "Name: James");

        assertTrue(actual.contains("action=\"/portraits\""));
        assertTrue(actual.contains("method=\"POST\""));
        assertTrue(actual.contains("enctype=\"multipart/form-data\""));
        assertTrue(actual.contains("name=\"agentID\""));
        assertTrue(actual.contains("value=\"5\""));
        assertTrue(actual.contains("type=\"file\""));
        assertTrue(actual.contains("name=\"portrait\""));
    }

    @Test
    public void uploadFormOnlyOnAgentPagesTest() {
        WebView view = new WebView();

        assertFalse(view.readView("missions", 5, "Title: Op").contains("/portraits"));
    }

    @Test
    public void agentViewShowsSavedPortraitTest(@TempDir Path dir) throws IOException {
        Files.write(dir.resolve("1.png"), new byte[]{1, 2, 3});
        WebView view = new WebView(dir);

        String actual = view.readView("agents", 1, "Name: James");

        assertTrue(actual.contains("<img"));
        assertTrue(actual.contains("/portraits/1.png"));
    }

    @Test
    public void agentViewWithoutPortraitHasNoImageTest(@TempDir Path dir) {
        WebView view = new WebView(dir);

        assertFalse(view.readView("agents", 1, "Name: James").contains("<img"));
    }


    @Test
    public void generateHTMLWithUnreadMessagesTest() {
        WebView view = new WebView();

        String actual = view.generateHTML(
                "Custom Page", "Custom content", true
        );

        assertNotNull(actual);
        assertTrue(actual.contains("Custom content"));
        assertTrue(actual.contains("Unread Messages"));
    }

    @Test
    public void generateHTMLWithoutUnreadMessagesTest() {
        WebView view = new WebView();

        String actual = view.generateHTML(
                "Custom Page", "Custom content", false
        );

        assertNotNull(actual);
        assertTrue(actual.contains("Custom content"));
        assertFalse(actual.contains("Unread Messages"));
    }

    @Test
    public void readViewWithUnreadMessagesTest() {
        WebView view = new WebView();

        String actual = view.readView(
                "agents", 1, "Agent Name: James", true
        );

        assertNotNull(actual);
        assertTrue(actual.contains("Agent Name:"));
        assertTrue(actual.contains("James"));
        assertTrue(actual.contains("Unread Messages"));
        assertTrue(actual.contains("Edit this record"));
    }

    @Test
    public void readViewWithoutUnreadMessagesTest() {
        WebView view = new WebView();

        String actual = view.readView(
                "agents", 1, "Agent Name: James", false
        );

        assertNotNull(actual);
        assertTrue(actual.contains("Agent Name:"));
        assertTrue(actual.contains("James"));
        assertFalse(actual.contains("Unread Messages"));
    }

}