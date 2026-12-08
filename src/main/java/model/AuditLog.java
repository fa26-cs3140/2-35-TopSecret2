package model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class AuditLog implements AuditLogInterface {
    public enum SortType {
        ASCENDING,
        DESCENDING
    }

    private DataStoreInterface dataStore;

    public AuditLog(DataStoreInterface dataStore) {
        this.dataStore = dataStore;
    }

    public LoggedAction log(LoggedAction action) {
        try {
            dataStore.addLog(action);
            return action;
        } catch (IllegalArgumentException e) {
            return null;
        }

    }

    public List<LoggedAction> getLog() {
        try {
            List<LoggedAction> logList = dataStore.listLogs();
            return logList;
        } catch (IllegalStateException e) {
            return new ArrayList<>();
        }
    }

    // Get list of LoggedAction with filtering and or sorting
    public List<LoggedAction> getLogSpecial(
            Boolean filterEnabled,
            User filterByUser,
            SortType sort) {
        List<LoggedAction> activeList = getLog();

        // Filtering happens before sorting because the filtered list
        // may be smaller
        if (filterEnabled) {
            if (filterByUser == null) {
                return null;
            }

            activeList.removeIf(log -> {
                Boolean shouldDelete = false;
                User currUser = log.getUser();
                int currUserID = currUser.getUserID();

                // User IDs are compared instead of object because
                // instances are different
                if (currUserID != filterByUser.getUserID()) {
                    shouldDelete = true;
                }

                return shouldDelete;
            });
        }

        if (sort == SortType.DESCENDING) {
            activeList.sort(Comparator.comparing(log -> {
                return LocalDateTime.parse(log.getDateTime());
            }));
            return activeList;
        }

        activeList.sort(Comparator.comparing(log -> {
            return LocalDateTime.parse(log.getDateTime());
        }, Comparator.reverseOrder()));

        return activeList;

    }

}
