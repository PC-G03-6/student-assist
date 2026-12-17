package ro.studentassist.community.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.community.model.StudentConnection;

public interface StudentConnectionRepository extends JpaRepository<StudentConnection, String> {

    List<StudentConnection> findByRequesterIdOrAddresseeId(String requesterId, String addresseeId);
}
