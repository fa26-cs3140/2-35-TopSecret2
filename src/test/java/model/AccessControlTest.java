package model;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AccessControlTest {


    @TempDir
    Path tempDir;

    // Roles survive a restart: promote with one instance, verify with a new one.
    @Test
    void rolesPersistAcrossInstances() {
        Path rolesFile = tempDir.resolve("roles.txt");
        AccessControl first = new AccessControl(
                new HashSet<>(Set.of("admin")),
                new HashSet<>(Set.of("admin", "agent")), rolesFile);
        assertTrue(first.promoteUser("admin", "agent"));

        AccessControl second = new AccessControl(
                new HashSet<>(Set.of("admin")),
                new HashSet<>(Set.of("admin", "agent")), rolesFile);
        assertTrue(second.isAdmin("agent"));

        assertTrue(second.demoteUser("admin", "agent"));
        AccessControl third = new AccessControl(
                new HashSet<>(Set.of("admin")),
                new HashSet<>(Set.of("admin", "agent")), rolesFile);
        assertFalse(third.isAdmin("agent"));
    }

    @Test
    void registerFirstUserBecomesAdmin() {
        AccessControl accessControl = new AccessControl(Set.of(), Set.of());
        accessControl.registerUser("alice");
        assertTrue(accessControl.isAdmin("alice"));
        assertTrue(accessControl.hasPermission("alice", "create"));
    }

    @Test
    void registerLaterUserIsNotAdmin() {
        AccessControl accessControl = new AccessControl(
                Set.of("boss"), Set.of("boss", "alice"));
        accessControl.registerUser("carol");
        assertFalse(accessControl.isAdmin("carol"));
        assertTrue(accessControl.hasPermission("carol", "read"));
        assertFalse(accessControl.hasPermission("carol", "create"));
    }

    // A stale roles file naming someone else must not steal the
    // first account's admin: the database was empty at startup.
    @Test
    void firstUserBecomesAdminDespiteStaleRolesFile() throws Exception {
        Path rolesFile = tempDir.resolve("roles.txt");
        Files.write(rolesFile, List.of("user:ghost", "admin:ghost"));
        AccessControl accessControl = new AccessControl(
                new HashSet<>(), new HashSet<>(), rolesFile);
        accessControl.registerUser("alice");
        assertTrue(accessControl.isAdmin("alice"));
    }

    // The file's admins union with the database bootstrap admin:
    // neither side loses its admin.
    @Test
    void fileAdminsUnionWithBootstrapAdmin() throws Exception {
        Path rolesFile = tempDir.resolve("roles.txt");
        Files.write(rolesFile, List.of("user:ghost", "admin:ghost"));
        AccessControl accessControl = new AccessControl(
                new HashSet<>(Set.of("boss")),
                new HashSet<>(Set.of("boss")), rolesFile);
        assertTrue(accessControl.isAdmin("boss"));
        assertTrue(accessControl.isAdmin("ghost"));
    }

    // Only the first account gets admin, even with a stale file:
    // the second real user is a standard user.
    @Test
    void laterUserIsNotAdminWithStaleRolesFile() throws Exception {
        Path rolesFile = tempDir.resolve("roles.txt");
        Files.write(rolesFile, List.of("user:ghost", "admin:ghost"));
        AccessControl accessControl = new AccessControl(
                new HashSet<>(), new HashSet<>(), rolesFile);
        accessControl.registerUser("alice");
        accessControl.registerUser("bob");
        assertTrue(accessControl.isAdmin("alice"));
        assertFalse(accessControl.isAdmin("bob"));
    }

    @Test
    void registerFirstUserPersistsAcrossInstances() {
        Path rolesFile = tempDir.resolve("roles.txt");
        AccessControl first = new AccessControl(
                new HashSet<>(), new HashSet<>(), rolesFile);
        first.registerUser("alice");
        AccessControl second = new AccessControl(
                new HashSet<>(), new HashSet<>(), rolesFile);
        assertTrue(second.isAdmin("alice"));
    }

    @Test
    public void testIsAdmin() {
        Set<String> admins = new HashSet<>(Set.of("admin"));
        Set<String> users = new HashSet<>(Set.of("admin", "agent"));

        AccessControl accessControl = new AccessControl(admins, users);

        assertTrue(accessControl.isAdmin("admin"));
        assertFalse(accessControl.isAdmin("agent"));
    }

    @Test
    public void testPromoteUser() {
        Set<String> admins = new HashSet<>(Set.of("admin"));
        Set<String> users = new HashSet<>(Set.of("admin", "agent"));

        AccessControl accessControl = new AccessControl(admins, users);

        assertTrue(accessControl.promoteUser("admin", "agent"));
        assertTrue(accessControl.isAdmin("agent"));
    }

    @Test
    public void testDemoteUser() {
        Set<String> admins = new HashSet<>(Set.of("admin", "admin2"));
        Set<String> users = new HashSet<>(Set.of("admin", "admin2", "agent"));

        AccessControl accessControl = new AccessControl(admins, users);

        assertTrue(accessControl.demoteUser("admin", "admin2"));
        assertFalse(accessControl.isAdmin("admin2"));
    }

    @Test
    public void testCannotDemoteSelf() {
        Set<String> admins = new HashSet<>(Set.of("admin"));
        Set<String> users = new HashSet<>(Set.of("admin", "agent"));

        AccessControl accessControl = new AccessControl(admins, users);

        assertFalse(accessControl.demoteUser("admin", "admin"));
        assertTrue(accessControl.isAdmin("admin"));
    }

    @Test
    public void testHasPermission() {
        Set<String> admins = new HashSet<>(Set.of("admin"));
        Set<String> users = new HashSet<>(Set.of("admin", "agent"));

        AccessControl accessControl = new AccessControl(admins, users);

        assertTrue(accessControl.hasPermission("admin", "read"));
        assertTrue(accessControl.hasPermission("agent", "read"));
        assertTrue(accessControl.hasPermission("admin", "create"));
        assertFalse(accessControl.hasPermission("agent", "create"));
        assertTrue(accessControl.hasPermission("admin", "audit_log"));
        assertFalse(accessControl.hasPermission("agent", "audit_log"));
    }
}
