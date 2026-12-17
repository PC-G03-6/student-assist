package ro.studentassist.community.model;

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
        name = "student_connections",
        indexes = {
                @Index(name = "idx_conn_requester", columnList = "requester_id"),
                @Index(name = "idx_conn_addressee", columnList = "addressee_id")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentConnection {

    @Id
    @Column(name = "pair_key", nullable = false, length = 140)
    private String pairKey;

    @Column(name = "requester_id", nullable = false, length = 64)
    private String requesterId;

    @Column(name = "addressee_id", nullable = false, length = 64)
    private String addresseeId;

    @Column(nullable = false)
    private boolean accepted;

    @Column(nullable = false)
    private long updatedEpochMs;

    /** Returns a canonical symmetric pair key for two user/peer IDs regardless of argument order. */
    public static String buildPairKey(String userA, String userB) {
        if (userA.compareTo(userB) <= 0) {
            return userA + "::" + userB;
        }
        return userB + "::" + userA;
    }

    /** Resolves this connection's status from the perspective of the given viewer ID. */
    public ConnectionStatus statusFor(String viewerId) {
        if (accepted) {
            return ConnectionStatus.CONNECTED;
        }
        if (requesterId.equals(viewerId)) {
            return ConnectionStatus.PENDING;
        }
        return ConnectionStatus.INCOMING;
    }
}
