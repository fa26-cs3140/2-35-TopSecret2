package model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;

import static model.AuditLog.SortType.ASCENDING;
import static model.AuditLog.SortType.DESCENDING;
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
    void logSortTestAscending() {
        User sampleUser1 = new User(
                1,
                "smitty_werbenmanjensen"
        );

        LoggedAction sampleAction1 = new LoggedAction(
                1,
                sampleUser1,
                "2026-11-20T16:46:20.350122",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction2 = new LoggedAction(
                0,
                sampleUser1,
                "2026-11-20T16:45:54.067758",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction3 = new LoggedAction(
                1,
                sampleUser1,
                "2026-11-20T16:46:43.181749",
                "Secret Recipes"
        );
        ArrayList<LoggedAction> expectedList = new ArrayList<>();

        // This is the sorted order
        expectedList.add(sampleAction2);
        expectedList.add(sampleAction1);
        expectedList.add(sampleAction3);


        ArrayList<LoggedAction> inputList = new ArrayList<>();

        inputList.add(sampleAction1);
        inputList.add(sampleAction2);
        inputList.add(sampleAction3);

        when(mockDataStore.listLogs()).thenReturn(inputList);

        List<LoggedAction> outputList =
                testedAuditLog.getLogSpecial(false, null, ASCENDING);

        assertNotNull(outputList);

        assertEquals(expectedList.get(0).getDateTime(), outputList.get(0).getDateTime());
        assertEquals(expectedList.get(1).getDateTime(), outputList.get(1).getDateTime());
        assertEquals(expectedList.get(2).getDateTime(), outputList.get(2).getDateTime());
    }

    @Test
    void logSortTestDescending() {
        User sampleUser1 = new User(
                1,
                "smitty_werbenmanjensen"
        );

        LoggedAction sampleAction1 = new LoggedAction(
                1,
                sampleUser1,
                "2026-11-20T16:46:20.350122",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction2 = new LoggedAction(
                0,
                sampleUser1,
                "2026-11-20T16:45:54.067758",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction3 = new LoggedAction(
                1,
                sampleUser1,
                "2026-11-20T16:46:43.181749",
                "Secret Recipes"
        );
        ArrayList<LoggedAction> expectedList = new ArrayList<>();

        // This is the sorted order
        expectedList.add(sampleAction3);
        expectedList.add(sampleAction1);
        expectedList.add(sampleAction2);


        ArrayList<LoggedAction> inputList = new ArrayList<>();

        inputList.add(sampleAction1);
        inputList.add(sampleAction2);
        inputList.add(sampleAction3);

        when(mockDataStore.listLogs()).thenReturn(inputList);

        List<LoggedAction> outputList =
                testedAuditLog.getLogSpecial(false, null, DESCENDING);

        assertNotNull(outputList);

        assertEquals(expectedList.get(0).getDateTime(), outputList.get(0).getDateTime());
        assertEquals(expectedList.get(1).getDateTime(), outputList.get(1).getDateTime());
        assertEquals(expectedList.get(2).getDateTime(), outputList.get(2).getDateTime());
    }

    void logFilterTest() {
        User sampleUser1 = new User(
                1,
                "smitty_werbenmanjensen"
        );

        User sampleUser2 = new User(
                7,
                "james_bond"
        );

        LoggedAction sampleAction1 = new LoggedAction(
                0,
                sampleUser1,
                "2026-11-20T16:45:54.067758",
                "Drinking Hat Manual"
        );

        LoggedAction sampleAction2 = new LoggedAction(
                1,
                sampleUser2,
                "2026-11-20T16:46:20.350122",
                "Drinking Hat Manual"
        );


        LoggedAction sampleAction3 = new LoggedAction(
                1,
                sampleUser2,
                "2026-11-20T16:46:43.181749",
                "Secret Recipes"
        );

        ArrayList<LoggedAction> inputList = new ArrayList<>();

        inputList.add(sampleAction1);
        inputList.add(sampleAction2);
        inputList.add(sampleAction3);

        when(mockDataStore.listLogs()).thenReturn(inputList);

        List<LoggedAction> outputList =
                testedAuditLog.getLogSpecial(
                        true,
                        sampleUser2,
                        ASCENDING
                );

        assertNotNull(outputList);

        assertEquals(2, outputList.size());

        assertEquals(
                inputList.get(1).getDateTime(),
                outputList.get(0).getDateTime()
        );

        assertEquals(
                inputList.get(2).getDateTime(),
                outputList.get(1).getDateTime()
        );
    }
}