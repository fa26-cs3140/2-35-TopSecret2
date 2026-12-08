package model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;


class AuditLogTest {
    private DataStoreInterface mockDataStore;
    AuditLogInterface testedAuditLog;

    @BeforeEach
    void setUp() {
        mockDataStore = Mockito.mock(SQLiteDataStore.class);
        testedAuditLog = new AuditLog(mockDataStore);
    }

    @Test
    void logEntryTest1() {
        User sampleUser = new User(
                1,
                "smitty_werbenmanjensen");
        LoggedAction sampleAction = new LoggedAction(
                0,
                sampleUser,
                "February 22, 2002 8:15 PM",
                "Drinking Hat Manual");

        assertEquals(sampleAction, testedAuditLog.log(sampleAction));
        verify(mockDataStore).addLog(sampleAction);
    }

    @Test
    void logEntryTest2() {
        User sampleUser = new User(
                1,
                "smitty_werbenmanjensen");
        LoggedAction sampleAction = new LoggedAction(
                1,
                sampleUser,
                "February 22, 2002 8:15 PM",
                "Drinking Hat Manual"
        );

        assertEquals(sampleAction, testedAuditLog.log(sampleAction));
        verify(mockDataStore).addLog(sampleAction);
    }

    @Test
    void logEntryTest3() {
        User sampleUser = new User(
                1,
                "smitty_werbenmanjensen"
        );
        LoggedAction sampleAction = new LoggedAction(
                0,
                sampleUser,
                "March 21, 2026 5:36 PM",
                "Secret Recipes"
        );

        assertEquals(sampleAction, testedAuditLog.log(sampleAction));
        verify(mockDataStore).addLog(sampleAction);
    }

    @Test
    void logEntryTest4() {
        User sampleUser = new User(
                7,
                "james_bond"
        );
        LoggedAction sampleAction = new LoggedAction(
                0,
                sampleUser,
                "March 21, 2026 5:36 PM",
                "Secret Recipes"
        );

        assertEquals(sampleAction, testedAuditLog.log(sampleAction));
        verify(mockDataStore).addLog(sampleAction);
    }

    @Test
    void logReadTest() {
        User sampleUser1 = new User(
                1,
                "smitty_werbenmanjensen"
        );
        User sampleUser2 = new User(
                7,
                "james_bond"
        );

        LoggedAction sampleAction1 = new LoggedAction(
                1,
                sampleUser1,
                "February 22, 2002 8:15 PM",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction2 = new LoggedAction(
                0,
                sampleUser1,
                "February 22, 2002 8:36 PM",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction3 = new LoggedAction(
                1,
                sampleUser1,
                "March 21, 2026 5:33 PM",
                "Secret Recipes"
        );

        LoggedAction sampleAction4 = new LoggedAction(
                0,
                sampleUser2,
                "March 21, 2026 5:36 PM",
                "Secret Recipes"
        );


        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                sampleAction1,
                sampleAction2,
                sampleAction3,
                sampleAction4
        ));

        when(mockDataStore.listLogs()).thenReturn(sampleList);
        assertEquals(sampleList, testedAuditLog.getLog());
    }

    @Test
    void getLogSpecialDescendingNewestFirst() {
        User alice = new User(1, "alice");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "old"),
                new LoggedAction(0, alice, "2026-01-03T10:00:00", "new"),
                new LoggedAction(0, alice, "2026-01-02T10:00:00", "mid")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                false, null, AuditLog.SortType.DESCENDING);

        assertEquals(List.of("new", "mid", "old"),
                List.of(result.get(0).getRecord(), result.get(1).getRecord(), result.get(2).getRecord()));
    }

    @Test
    void getLogSpecialAscendingOldestFirst() {
        User alice = new User(1, "alice");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-03T10:00:00", "new"),
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "old"),
                new LoggedAction(0, alice, "2026-01-02T10:00:00", "mid")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                false, null, AuditLog.SortType.ASCENDING);

        assertEquals(List.of("old", "mid", "new"),
                List.of(result.get(0).getRecord(), result.get(1).getRecord(), result.get(2).getRecord()));
    }

    @Test
    void getLogSpecialFilterKeepsOnlyUser() {
        User alice = new User(1, "alice");
        User boss = new User(2, "boss");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "alice entry"),
                new LoggedAction(0, boss, "2026-01-02T10:00:00", "boss entry"),
                new LoggedAction(1, alice, "2026-01-03T10:00:00", "alice second")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                true, new User(1, "alice"), AuditLog.SortType.ASCENDING);

        assertEquals(2, result.size());
        assertEquals("alice entry", result.get(0).getRecord());
        assertEquals("alice second", result.get(1).getRecord());
    }

    @Test
    void getLogSpecialNullFilterUserReturnsEmpty() {
        User alice = new User(1, "alice");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "alice entry")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                true, null, AuditLog.SortType.DESCENDING);

        assertNotNull(result);
        assertTrue(result.isEmpty());
    }

    @Test
    void getLogSpecialNullUserEntryDoesNotThrow() {
        User alice = new User(1, "alice");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, null, "2026-01-01T10:00:00", "no user"),
                new LoggedAction(0, alice, "2026-01-02T10:00:00", "alice entry")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                true, new User(1, "alice"), AuditLog.SortType.ASCENDING);

        assertEquals(1, result.size());
        assertEquals("alice entry", result.get(0).getRecord());
    }

    @Test
    void getLogSpecialNullFilterEnabledMeansNoFiltering() {
        User alice = new User(1, "alice");
        User boss = new User(2, "boss");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "alice entry"),
                new LoggedAction(0, boss, "2026-01-02T10:00:00", "boss entry")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(
                null, alice, AuditLog.SortType.ASCENDING);

        assertEquals(2, result.size());
    }

    @Test
    void getLogSpecialNullSortMeansDescending() {
        User alice = new User(1, "alice");
        ArrayList<LoggedAction> sampleList = new ArrayList<>(List.of(
                new LoggedAction(0, alice, "2026-01-01T10:00:00", "old"),
                new LoggedAction(0, alice, "2026-01-03T10:00:00", "new"),
                new LoggedAction(0, alice, "2026-01-02T10:00:00", "mid")));
        when(mockDataStore.listLogs()).thenReturn(sampleList);

        List<LoggedAction> result = testedAuditLog.getLogSpecial(false, null, null);

        assertEquals(List.of("new", "mid", "old"),
                List.of(result.get(0).getRecord(), result.get(1).getRecord(), result.get(2).getRecord()));
    }
}
