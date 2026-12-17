package ro.studentassist.community.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

public record UpdateStudentProfileRequest(
        @NotBlank String name,
        @NotBlank String facultyId,
        String facultyLabel,
        @NotBlank String specialization,
        @NotBlank String year,
        String group,
        String bio,
        @NotBlank String lookingFor,
        @NotEmpty List<String> interests) {
}
