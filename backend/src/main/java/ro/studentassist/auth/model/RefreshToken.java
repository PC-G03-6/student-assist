package ro.studentassist.auth.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "auth_refresh_tokens",
        indexes = {
                @Index(name = "idx_refresh_tokens_user", columnList = "user_id"),
                @Index(name = "idx_refresh_tokens_family", columnList = "family_id")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

    @Id
    @Column(nullable = false, length = 128)
    private String tokenHash;

    @Column(name = "user_id", nullable = false, length = 64)
    private String userId;

    @Column(name = "family_id", nullable = false, length = 64)
    private String familyId;

    @Column(nullable = false, length = 128)
    private String accessToken;

    @Column(nullable = false)
    private long expiresAtEpochMs;

    @Column(nullable = false)
    private boolean revoked;
}
