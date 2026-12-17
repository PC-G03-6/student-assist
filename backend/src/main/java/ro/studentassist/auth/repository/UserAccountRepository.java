package ro.studentassist.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.auth.model.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, String> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);
}
