package ro.studentassist.auth.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.auth.model.RefreshToken;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {

    List<RefreshToken> findByFamilyId(String familyId);

    List<RefreshToken> findByUserId(String userId);

    void deleteByExpiresAtEpochMsLessThan(long nowEpochMs);
}
