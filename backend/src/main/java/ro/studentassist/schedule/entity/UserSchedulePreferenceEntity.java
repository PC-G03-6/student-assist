package ro.studentassist.schedule.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Entitate JPA pentru preferințele personale de orar ale unui student autentificat
 * (specializare, grupă, subgrupă și lista de activități selectate).
 */
@Entity
@Table(name = "user_schedule_preferences")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserSchedulePreferenceEntity {

    @Id
    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "specialization_id", nullable = false, length = 64)
    private String specializationId;

    @Column(name = "group_id", nullable = false, length = 64)
    private String groupId;

    @Column(name = "subgroup", length = 64)
    private String subgroup;

    @Column(name = "selected_event_ids_csv", nullable = false, columnDefinition = "TEXT")
    private String selectedEventIdsCsv;

    @Column(name = "updated_at_epoch_ms", nullable = false)
    private Long updatedAtEpochMs;

    public List<String> getSelectedEventIdsList() {
        if (selectedEventIdsCsv == null || selectedEventIdsCsv.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(selectedEventIdsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    public void setSelectedEventIdsList(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            this.selectedEventIdsCsv = "";
            return;
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String id : ids) {
            if (id != null && !id.isBlank()) {
                unique.add(id.trim());
            }
        }
        this.selectedEventIdsCsv = String.join(",", unique);
    }
}
