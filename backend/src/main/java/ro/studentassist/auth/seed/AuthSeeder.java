package ro.studentassist.auth.seed;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ro.studentassist.auth.model.UserAccount;
import ro.studentassist.auth.repository.UserAccountRepository;
import ro.studentassist.auth.service.PasswordHasher;

@Component
@RequiredArgsConstructor
public class AuthSeeder implements ApplicationRunner {

    public static final String DEMO_EMAIL = "alex.popescu@stud.ubbcluj.ro";

    private final UserAccountRepository userAccountRepository;
    private final PasswordHasher passwordHasher;

    /** Seeds the default demo student account if it does not exist yet. */
    @Override
    public void run(ApplicationArguments args) {
        if (userAccountRepository.findByEmailIgnoreCase(DEMO_EMAIL).isEmpty()) {
            UserAccount demo = UserAccount.builder()
                    .id("me")
                    .email(DEMO_EMAIL)
                    .passwordHash(passwordHasher.hash("student123"))
                    .name("Alex Popescu")
                    .facultyId("fmi")
                    .facultyLabel("UBB FMI")
                    .specialization("Informatica Romana")
                    .year("Anul 3")
                    .groupCode("231")
                    .createdAt("2026-12-01")
                    .build();
            userAccountRepository.save(demo);
        }
    }
}
