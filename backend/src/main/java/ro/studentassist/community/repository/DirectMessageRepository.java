package ro.studentassist.community.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.community.model.DirectMessage;

public interface DirectMessageRepository extends JpaRepository<DirectMessage, String> {

    List<DirectMessage> findByPeerIdOrderByCreatedEpochMsAsc(String peerId);

    boolean existsByPeerId(String peerId);

    List<DirectMessage> findByConversationKeyOrderByCreatedEpochMsAsc(String conversationKey);

    boolean existsByConversationKey(String conversationKey);
}
