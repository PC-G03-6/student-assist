package ro.studentassist.auth.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.auth.model.AuthSession;

public interface AuthSessionRepository extends JpaRepository<AuthSession, String> {

    List<AuthSession> findByUserId(String userId);

    void deleteByUserId(String userId);

    void deleteByExpiresAtEpochMsLessThan(long nowEpochMs);
}
