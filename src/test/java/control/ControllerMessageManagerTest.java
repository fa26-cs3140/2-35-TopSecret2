package control;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Integration tests: a real MessageManager over a real
// SQLiteDataStore on a test database, behind the full
// Controller. Users, access, and audit stay mocked: this file
// tests the controller-to-messages wiring only, that is,
// sending and viewing through real persisted messages. The
// manager's user side stays mocked; it is stored but never
// used by create or retrieve.
// Run: .\gradlew test --tests "control.ControllerMessageManagerTest" --console=plain
public class ControllerMessageManagerTest {
    @TempDir
    Path tempDir;

    private SQLiteDataStore store;
    private Agent courier;
    private User boss;
    private Controller controller;
    private MessageManager messages;

    @BeforeEach
    void setUp() throws Exception {
        String databaseUrl = "jdbc:sqlite:" + tempDir.resolve("test.db");
        store = new SQLiteDataStore(databaseUrl);
        courier = store.addAgent(new Agent(1, "Courier", "1990-05-05", null, "Test agent", Agent.Statuses.ACTIVE));
        boss = store.addUser(new User(-1, "boss"));
        UserManagerInterface users = mock(UserManagerInterface.class);
        when(users.getUserByUsername("boss")).thenReturn(boss);
        messages = new MessageManager(store);
        controller = new Controller(users,
                mock(AccessControlInterface.class), store,
                mock(AuditLogInterface.class), messages, mock(SessionManager.class));
    }

    @AfterEach
    void tearDown() throws Exception {
        store.close();
    }

    @Test
    void sendMessagePersistsRealMessage() {
        assertEquals("Message sent to Courier",
                controller.sendMessage("boss", "Courier", "Meet at dawn"));
        List<Message> found = store.listMessagesForAgent(courier);
        assertEquals(1, found.size());
        assertEquals("Meet at dawn", found.get(0).getMessageContent());
    }

    @Test
    void viewMessagesReturnsRealMessage() {
        controller.sendMessage("boss", "Courier", "Meet at dawn");
        assertEquals("Meet at dawn (unread)", controller.viewMessages("courier"));
    }

    @Test
    void viewMessagesReturnsNoMessagesWhenNone() {
        assertEquals("No messages", controller.viewMessages("courier"));
    }

    @Test
    void viewMessagesReturnsNoMessagesForUnknownUser() {
        assertEquals("No messages", controller.viewMessages("nobody"));
    }

    @Test
    void sendMessageRejectsUnknownAgent() {
        assertEquals("No agent found with this name",
                controller.sendMessage("boss", "Nobody", "Hello"));
        assertTrue(store.listMessagesForAgent(courier).isEmpty());
    }

    @Test
    void sendMessageFindsSeededAgentByName() {
        assertEquals("Message sent to Ghost",
                controller.sendMessage("boss", "ghost", "Seeded hello"));
        assertEquals("Seeded hello (unread)", controller.viewMessages("GHOST"));
    }

    @Test
    void viewMessagesJoinsMultipleMessages() {
        controller.sendMessage("boss", "Courier", "First");
        controller.sendMessage("boss", "Courier", "Second");
        assertEquals("First (unread)\nSecond (unread)", controller.viewMessages("courier"));
    }

    @Test
    void hasUnreadMessagesTrueAfterSend() {
        controller.sendMessage("boss", "Courier", "Meet at dawn");
        assertTrue(controller.hasUnreadMessages("courier"));
    }

    @Test
    void hasUnreadMessagesFalseAfterRead() {
        controller.sendMessage("boss", "Courier", "Meet at dawn");
        assertEquals("1 : Meet at dawn", controller.readMessage("Courier", 1));
        assertFalse(controller.hasUnreadMessages("courier"));
    }

    @Test
    void hasUnreadMessagesFalseWhenNone() {
        assertFalse(controller.hasUnreadMessages("courier"));
    }

    @Test
    void hasUnreadMessagesFalseForUnknownUser() {
        assertFalse(controller.hasUnreadMessages("nobody"));
    }

    @Test
    void readMessageChangesReadStatus(){
        controller.sendMessage("boss", "Courier", "First");
        String msg = controller.readMessage("Courier",1);
        assertEquals("1 : First", msg);
        List<Message> msgs = new ArrayList<>();
        try {
            msgs = messages.retrieveMessages(courier);
        }catch (Exception e){
            fail();
        }

        for (Message m : msgs) {
            if (m.getMessageContent().equals("First")){
                assertEquals("First", m.getMessageContent());
                assertTrue(m.isRead());
            }
        }

    }

    @Test
    void hasUnreadMessagesTrueWhenOneOfTwoUnread() {
        controller.sendMessage("boss", "Courier", "First");
        controller.sendMessage("boss", "Courier", "Second");
        assertEquals("1 : First", controller.readMessage("Courier", 1));
        assertTrue(controller.hasUnreadMessages("courier"));
    }

    @Test
    void readMessageReturnsNotFoundForUnknownId() {
        controller.sendMessage("boss", "Courier", "First");
        assertEquals("No message found with this id",
                controller.readMessage("Courier", 99));
    }

    @Test
    void viewMessagesShowsOnlyOwnMessages() {
        controller.sendMessage("boss", "Courier", "For Courier");
        controller.sendMessage("boss", "Ghost", "For Ghost");
        assertEquals("For Courier (unread)", controller.viewMessages("courier"));
    }
}
