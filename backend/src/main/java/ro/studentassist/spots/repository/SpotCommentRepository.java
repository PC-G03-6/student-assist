package ro.studentassist.spots.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.spots.model.SpotComment;

public interface SpotCommentRepository extends JpaRepository<SpotComment, String> {

    List<SpotComment> findBySpotIdOrderByCreatedEpochMsAsc(String spotId);

    List<SpotComment> findBySpotIdInOrderByCreatedEpochMsAsc(Collection<String> spotIds);

    void deleteBySpotId(String spotId);
}
