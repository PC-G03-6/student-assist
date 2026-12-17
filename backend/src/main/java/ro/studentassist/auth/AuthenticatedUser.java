package ro.studentassist.auth;

public record AuthenticatedUser(
        String userId,
        String email,
        String name,
        String facultyId,
        String facultyLabel,
        String specialization,
        String year,
        String group) {
}
