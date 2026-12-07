package model;

import java.util.ArrayList;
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

}
