package ro.studentassist.auth;

import java.util.List;
import java.util.Optional;

public interface AuthContext {

    /** Resolves the authenticated user from a Bearer Authorization header, or returns empty if absent/invalid. */
    Optional<AuthenticatedUser> resolveUser(String authorizationHeader);

    /** Returns the authenticated user or throws an unauthorized exception when missing or invalid. */
    AuthenticatedUser requireUser(String authorizationHeader);

    /** Lists all registered student accounts as public authenticated identity summaries. */
    List<AuthenticatedUser> listAllUsers();

    /** Synchronizes updated student profile fields back into the user's account record. */
    void syncUserIdentity(
            String userId,
            String name,
            String facultyId,
            String facultyLabel,
            String specialization,
            String year,
            String group);
}
