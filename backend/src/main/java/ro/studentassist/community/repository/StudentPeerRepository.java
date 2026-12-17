package ro.studentassist.community.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.community.model.ConnectionStatus;
import ro.studentassist.community.model.StudentPeer;

public interface StudentPeerRepository extends JpaRepository<StudentPeer, String> {

    List<StudentPeer> findByStatus(ConnectionStatus status);
}
