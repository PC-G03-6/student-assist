package ro.studentassist.schedule.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ro.studentassist.schedule.entity.GroupEntity;

import java.util.List;
import java.util.Optional;

/**
 * Repository JPA pentru grupele academice.
 */
public interface GroupRepository extends JpaRepository<GroupEntity, String> {

    Optional<GroupEntity> findFirstByIdIgnoreCase(String id);

    List<GroupEntity> findAllByOrderByIdAsc();

    List<GroupEntity> findBySpecializationIdIgnoreCaseOrderByIdAsc(String specializationId);

    List<GroupEntity> findByYearOrderByIdAsc(Integer year);

    List<GroupEntity> findBySpecializationIdIgnoreCaseAndYearOrderByIdAsc(String specializationId, Integer year);

    List<GroupEntity> findBySpecializationIdInOrderByIdAsc(List<String> specializationIds);

    List<GroupEntity> findBySpecializationIdInAndYearOrderByIdAsc(List<String> specializationIds, Integer year);
}
