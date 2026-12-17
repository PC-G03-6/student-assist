package ro.studentassist.schedule.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ro.studentassist.schedule.entity.UserSchedulePreferenceEntity;

/**
 * Repository JPA pentru preferințele de orar ale studenților autentificați.
 */
public interface UserSchedulePreferenceRepository extends JpaRepository<UserSchedulePreferenceEntity, String> {
}
