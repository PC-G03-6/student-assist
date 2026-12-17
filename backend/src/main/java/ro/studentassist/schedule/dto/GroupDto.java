package ro.studentassist.schedule.dto;

import ro.studentassist.schedule.entity.GroupEntity;

import java.util.List;

/**
 * DTO pentru o grupă academică UBB FMI expusă prin API.
 */
public record GroupDto(
        String id,
        String name,
        String specializationId,
        Integer year,
        List<String> subgroups
) {
    public static GroupDto from(GroupEntity entity) {
        return new GroupDto(
                entity.getId(),
                entity.getName(),
                entity.getSpecializationId(),
                entity.getYear(),
                entity.getSubgroupsList()
        );
    }
}
