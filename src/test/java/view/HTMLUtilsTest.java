package view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class HTMLUtilsTest {

    @Test
    public void escapeHTMLTest1() {
        String actual = HTMLUtils.escapeHTML("<script>alert(\"test\")</script> & 'hello'");

        String expected = "&lt;script&gt;alert(&quot;test&quot;)&lt;/script&gt; &amp; &#39;hello&#39;";

        assertEquals(expected, actual);
    }

    @Test
    public void escapeHTMLTest2() {
        String actual = HTMLUtils.escapeHTML(null);

        assertEquals("", actual);
    }

    @Test
    public void createPageTest1() {
        String actual = HTMLUtils.createPage("Test Page", "<h1>Hello</h1>");

        assertTrue(actual.contains("<title>Test Page</title>"));
        assertTrue(actual.contains("<h1>Hello</h1>"));
        assertTrue(actual.contains("site-nav"));
        assertTrue(actual.contains("<style>"));
    }

    @Test
    public void createPageTest2() {
        String actual = HTMLUtils.createPage("<Test>", null);

        assertTrue(actual.contains("<title>&lt;Test&gt;</title>"));
        assertTrue(actual.contains("site-nav"));
    }

    @Test
    public void createHeadingTest1() {
        String actual = HTMLUtils.createHeading("Hello World");

        String expected = "<h1>Hello World</h1>";

        assertEquals(expected, actual);
    }

    @Test
    public void createHeadingTest2() {
        String actual = HTMLUtils.createHeading("<script>");

        String expected = "<h1>&lt;script&gt;</h1>";

        assertEquals(expected, actual);
    }

    @Test
    public void createTextBlockTest1() {
        String actual = HTMLUtils.createTextBlock("Line 1\nLine 2");

        String expected = "<pre>Line 1\nLine 2</pre>";

        assertEquals(expected, actual);
    }

    @Test
    public void createTextBlockTest2() {
        String actual = HTMLUtils.createTextBlock("<script>");

        String expected = "<pre>&lt;script&gt;</pre>";

        assertEquals(expected, actual);
    }

    @Test
    public void createLinkTest1() {
        String actual = HTMLUtils.createLink("/browse", "Browse Records");

        String expected = "<a href=\"/browse\">Browse Records</a>";

        assertEquals(expected, actual);
    }

    @Test
    public void createLinkTest2() {
        String actual = HTMLUtils.createLink("/search?a=1&b=2", "<Search>");

        String expected = "<a href=\"/search?a=1&amp;b=2\">&lt;Search&gt;</a>";

        assertEquals(expected, actual);
    }

    @Test
    public void createLinkListTest1() {
        String[][] links = {
                {"/agents", "Browse Agents"},
                {"/missions", "Browse Missions"}
        };

        String actual = HTMLUtils.createLinkList(links);

        String expected = "<ul>"
                + "<li><a href=\"/agents\">Browse Agents</a></li>"
                + "<li><a href=\"/missions\">Browse Missions</a></li>"
                + "</ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createLinkListTest2() {
        String actual = HTMLUtils.createLinkList(null);

        String expected = "<ul></ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createLinkListTest3() {
        String[][] links = {
                {"/agents", "Browse Agents"},
                null,
                {"/missions"},
                {"/facilities", "Browse Facilities"}
        };

        String actual = HTMLUtils.createLinkList(links);

        String expected = "<ul>"
                + "<li><a href=\"/agents\">Browse Agents</a></li>"
                + "<li><a href=\"/facilities\">Browse Facilities</a></li>"
                + "</ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createIDFormTest1() {
        String actual = HTMLUtils.createIDForm("/read", "Enter ID:");

        String expected = """
                <form method="GET" action="/read">
                    <label for="id">Enter ID:</label>
                    <input type="number" id="id" name="id" required>
                    <button type="submit">Read</button>
                </form>
                """;

        assertEquals(expected, actual);
    }

    @Test
    public void createIDFormTest2() {
        String actual = HTMLUtils.createIDForm("/read?a=1&b=2", "<Enter ID>");

        String expected = """
                <form method="GET" action="/read?a=1&amp;b=2">
                    <label for="id">&lt;Enter ID&gt;</label>
                    <input type="number" id="id" name="id" required>
                    <button type="submit">Read</button>
                </form>
                """;

        assertEquals(expected, actual);
    }

    @Test
    public void createReadFormTest1() {
        String actual = HTMLUtils.createReadForm("Agent");

        String expected = """
                <form method="GET" action="/read">
                    <input type="hidden" name="type" value="Agent">
                
                    <label for="id">Enter Agent ID:</label>
                    <input type="number" id="id" name="id" required>
                
                    <button type="submit">Read</button>
                </form>
                """;

        assertEquals(expected, actual);
    }

    @Test
    public void createBackLinkTest1() {
        String actual = HTMLUtils.createBackLink();

        String expected = "<a href=\"/\">Back to Main Menu</a>";

        assertEquals(expected, actual);
    }


    @Test
    public void createPageWithUnreadMessagesTest() {
        String actual = HTMLUtils.createPage(
                "Messages", "<h1>Messages</h1>", true
        );

        assertNotNull(actual);
        assertTrue(actual.contains("<title>Messages</title>"));
        assertTrue(actual.contains("<h1>Messages</h1>"));
        assertTrue(actual.contains("Unread Messages"));
    }

    @Test
    public void createPageWithoutUnreadMessagesTest() {
        String actual = HTMLUtils.createPage(
                "Messages", "<h1>Messages</h1>", false
        );

        assertNotNull(actual);
        assertTrue(actual.contains("<title>Messages</title>"));
        assertTrue(actual.contains("<h1>Messages</h1>"));
        assertFalse(actual.contains("Unread Messages"));
    }

    @Test
    public void createPageWithUnreadMessagesEscapesTitleTest() {
        String actual = HTMLUtils.createPage(
                "<Messages>", "Content", true
        );

        assertTrue(actual.contains("<title>&lt;Messages&gt;</title>"));
    }

    // Links for one record line, and lists of them.

    @Test
    public void createRecordLinkTest1() {
        String actual = HTMLUtils.createRecordLink("agents", "12 : Ghost");

        String expected = "<a href=\"/read?type=agents&amp;id=12\">12 : Ghost</a>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRecordLinkNullLineTest() {
        assertEquals("", HTMLUtils.createRecordLink("agents", null));
    }

    @Test
    public void createRecordLinkLineWithoutIdTest() {
        assertEquals("Ghost", HTMLUtils.createRecordLink("agents", "Ghost"));
    }

    @Test
    public void createRecordLinkNonNumericIdTest() {
        assertEquals("abc : Ghost", HTMLUtils.createRecordLink("agents", "abc : Ghost"));
    }

    @Test
    public void createRecordLinkEscapesLabelTest() {
        String actual = HTMLUtils.createRecordLink("agents", "12 : <Ghost>");

        String expected = "<a href=\"/read?type=agents&amp;id=12\">12 : &lt;Ghost&gt;</a>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRecordLinkKeepsExtraColonsInLabelTest() {
        String actual = HTMLUtils.createRecordLink("briefs", "3 : Title: Part Two");

        String expected = "<a href=\"/read?type=briefs&amp;id=3\">3 : Title: Part Two</a>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRelatedListNullTest() {
        assertEquals("<p>None</p>", HTMLUtils.createRelatedList("agents", null));
    }

    @Test
    public void createRelatedListBlankTest() {
        assertEquals("<p>None</p>", HTMLUtils.createRelatedList("agents", "   "));
    }

    @Test
    public void createRelatedListNoneTest() {
        assertEquals("<p>None</p>", HTMLUtils.createRelatedList("agents", "None"));
    }

    @Test
    public void createRelatedListSingleRecordTest() {
        String actual = HTMLUtils.createRelatedList("agents", "1 : Ghost");

        String expected = "<ul><li><a href=\"/read?type=agents&amp;id=1\">1 : Ghost</a></li></ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRelatedListMultipleRecordsTest() {
        String actual = HTMLUtils.createRelatedList("agents", "1 : Ghost\n2 : Agent Two");

        String expected = "<ul>"
                + "<li><a href=\"/read?type=agents&amp;id=1\">1 : Ghost</a></li>"
                + "<li><a href=\"/read?type=agents&amp;id=2\">2 : Agent Two</a></li>"
                + "</ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRelatedListSkipsBlankLinesTest() {
        String actual = HTMLUtils.createRelatedList("agents", "1 : Ghost\n\n2 : Agent Two\n");

        String expected = "<ul>"
                + "<li><a href=\"/read?type=agents&amp;id=1\">1 : Ghost</a></li>"
                + "<li><a href=\"/read?type=agents&amp;id=2\">2 : Agent Two</a></li>"
                + "</ul>";

        assertEquals(expected, actual);
    }

    @Test
    public void createRelatedListPlainLineTest() {
        String actual = HTMLUtils.createRelatedList("agents", "Ghost");

        assertEquals("<ul><li>Ghost</li></ul>", actual);
    }
}
