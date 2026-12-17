package ro.studentassist.schedule.dto;

import ro.studentassist.schedule.entity.ScheduleEventEntity;

/**
 * DTO pentru un eveniment de orar (curs, seminar sau laborator) conform docs/schedule-schema.json.
 */
public record ScheduleEventDto(
        String id,
        String groupId,
        String subgroup,
        String formation,
        String day,
        Integer dayIndex,
        Integer startHour,
        Integer endHour,
        String startTime,
        String endTime,
        String frequency,
        String frequencyLabel,
        String type,
        SubjectRef subject,
        TeacherRef teacher,
        RoomRef room
) {
    public record SubjectRef(String id, String name) {
    }

    public record TeacherRef(String id, String name) {
    }

    public record RoomRef(String id, String name, String buildingName, String address) {
    }

    public static ScheduleEventDto from(ScheduleEventEntity entity) {
        return new ScheduleEventDto(
                entity.getId(),
                entity.getGroupId(),
                entity.getSubgroup(),
                entity.getFormation(),
                entity.getDayName(),
                entity.getDayIndex(),
                entity.getStartHour(),
                entity.getEndHour(),
                entity.getStartTime(),
                entity.getEndTime(),
                entity.getFrequency(),
                entity.getFrequencyLabel(),
                entity.getEventType(),
                new SubjectRef(entity.getSubjectId(), entity.getSubjectName()),
                new TeacherRef(entity.getTeacherId(), entity.getTeacherName()),
                new RoomRef(
                        entity.getRoomId(),
                        entity.getRoomName(),
                        entity.getBuildingName(),
                        entity.getRoomAddress()
                )
        );
    }
}
