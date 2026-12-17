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
        name = "direct_messages",
        indexes = {
                @Index(name = "idx_direct_messages_peer", columnList = "peer_id"),
                @Index(name = "idx_direct_messages_conv", columnList = "conversation_key")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DirectMessage {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(name = "peer_id", nullable = false, length = 64)
    private String peerId;

    @Column(name = "conversation_key", length = 140)
    private String conversationKey;

    @Column(name = "sender_id", length = 64)
    private String senderId;

    @Column(nullable = false, length = 16)
    private String sender;

    @Column(nullable = false, length = 1000)
    private String text;

    @Column(nullable = false, length = 32)
    private String timestamp;

    @Column(nullable = false)
    private long createdEpochMs;
}
