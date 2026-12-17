package ro.studentassist.schedule.dto;

import ro.studentassist.schedule.entity.SpecializationEntity;

/**
 * DTO pentru o linie de studiu / specializare UBB FMI expusă prin API.
 */
public record SpecializationDto(
        String id,
        String name,
        String field,
        String language,
        String degree,
        Integer year
) {
    public static SpecializationDto from(SpecializationEntity entity) {
        return new SpecializationDto(
                entity.getId(),
                entity.getName(),
                entity.getField(),
                entity.getLanguage(),
                entity.getDegree(),
                entity.getYear()
        );
    }
}
