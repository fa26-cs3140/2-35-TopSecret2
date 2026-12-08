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
        if (Boolean.TRUE.equals(filterEnabled)) {
            if (filterByUser == null) {
                return new ArrayList<>();
            }

            activeList.removeIf(log -> {
                User currUser = log.getUser();
                // An entry with no user never matches a filter
                if (currUser == null) {
                    return true;
                }

                // User IDs are compared instead of object because
                // instances are different
                return currUser.getUserID() != filterByUser.getUserID();
            });
        }

        // No sort given means newest first
        if (sort == null) {
            sort = SortType.DESCENDING;
        }

        if (sort == SortType.DESCENDING) {
            activeList.sort(Comparator.comparing(log -> {
                return LocalDateTime.parse(log.getDateTime());
            }, Comparator.reverseOrder()));
            return activeList;
        }

        activeList.sort(Comparator.comparing(log -> {
            return LocalDateTime.parse(log.getDateTime());
        }));

        return activeList;

    }

}
