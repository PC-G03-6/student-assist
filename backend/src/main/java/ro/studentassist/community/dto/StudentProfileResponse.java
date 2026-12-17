package ro.studentassist.community.dto;

import java.util.List;

import ro.studentassist.community.model.StudentProfile;

public record StudentProfileResponse(
        String name,
        String facultyId,
        String facultyLabel,
        String specialization,
        String year,
        String group,
        String bio,
        String lookingFor,
        List<String> interests,
        long compatiblePeersCount) {

    /** Converts a StudentProfile entity into its API representation. */
    public static StudentProfileResponse from(StudentProfile profile, long compatiblePeersCount) {
        return new StudentProfileResponse(
                profile.getName(),
                profile.getFacultyId(),
                profile.getFacultyLabel(),
                profile.getSpecialization(),
                profile.getYear(),
                profile.getGroupCode(),
                profile.getBio(),
                profile.getLookingFor(),
                profile.getInterests(),
                compatiblePeersCount);
    }
}
