package model;

public interface AccessControlInterface {

    boolean isAdmin(String username);

    boolean promoteUser(String adminUsername, String targetUsername);

    boolean demoteUser(String adminUsername, String targetUsername);

    // A user created while the app is running joins the sets
    // right away; the first user ever is an admin.
    void registerUser(String username);

    boolean hasPermission(String username, String action);
}