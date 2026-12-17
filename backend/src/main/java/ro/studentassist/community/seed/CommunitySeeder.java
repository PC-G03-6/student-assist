package ro.studentassist.community.seed;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ro.studentassist.community.model.ConnectionStatus;
import ro.studentassist.community.model.DirectMessage;
import ro.studentassist.community.model.StudentConnection;
import ro.studentassist.community.model.StudentPeer;
import ro.studentassist.community.model.StudentProfile;
import ro.studentassist.community.repository.DirectMessageRepository;
import ro.studentassist.community.repository.StudentConnectionRepository;
import ro.studentassist.community.repository.StudentPeerRepository;
import ro.studentassist.community.repository.StudentProfileRepository;
import ro.studentassist.community.service.CommunityService;

@Component
@RequiredArgsConstructor
public class CommunitySeeder implements ApplicationRunner {

    private final StudentProfileRepository profileRepository;
    private final StudentPeerRepository peerRepository;
    private final DirectMessageRepository messageRepository;
    private final StudentConnectionRepository connectionRepository;

    /** Seeds the default student profile, UBB peer directory, connections, and chat messages when empty. */
    @Override
    public void run(ApplicationArguments args) {
        if (!profileRepository.existsById(CommunityService.DEFAULT_PROFILE_ID)) {
            profileRepository.save(defaultProfile());
        }
        if (peerRepository.count() == 0) {
            peerRepository.saveAll(defaultPeers());
        }
        if (connectionRepository.count() == 0) {
            connectionRepository.saveAll(defaultConnections());
        }
        if (messageRepository.count() == 0) {
            messageRepository.saveAll(defaultMessages());
        }
        backfillLegacyMessages();
    }

    private StudentProfile defaultProfile() {
        StudentProfile profile = StudentProfile.builder()
                .id(CommunityService.DEFAULT_PROFILE_ID)
                .name("Alex Popescu")
                .facultyId("fmi")
                .facultyLabel("UBB FMI")
                .specialization("Informatica Romana")
                .year("Anul 3")
                .groupCode("231")
                .bio("Student in anul 3 la FMI, stau in Hasdeu si caut colegi pentru hackathon, cafele intre cursuri si seri de board games.")
                .lookingFor("Proiecte & Hackathon")
                .build();
        profile.setInterests(List.of("Coding", "Cafea", "Board games", "Drumetii"));
        return profile;
    }

    private List<StudentPeer> defaultPeers() {
        return List.of(
                peer("peer-1", "Ioana Muresan", "IM", "#eff6ff", "#1d4ed8",
                        "fmi", "UBB FMI", "Informatica Romana", "Anul 3",
                        "Pasionata de backend si cloud, invat des la Meron sau BCU inainte de cursuri.",
                        "Coleg de studiu", List.of("Coding", "Cafea", "Citit", "Drumetii"),
                        "Meron Horea", ConnectionStatus.CONNECTED),
                peer("peer-2", "Mihai Dragan", "MD", "#fff7ed", "#c2410c",
                        "fmi", "UBB FMI", "Informatica Engleza", "Anul 2",
                        "Caut oameni pentru seri de Catan / Secret Hitler la Guild Hall si echipe de hackathon.",
                        "Proiecte & Hackathon", List.of("Coding", "Board games", "Gaming", "Startups"),
                        "The Guild Hall", ConnectionStatus.CONNECTED),
                peer("peer-3", "Daria Neagu", "DN", "#ecfdf5", "#047857",
                        "fsega", "UBB FSEGA", "Informatica Economica", "Anul 2",
                        "Imi place sa combin designul cu frontend-ul si sa descopar cafenele noi prin Centru.",
                        "Iesit la cafea", List.of("Cafea", "Fotografie", "Startups", "Filme"),
                        "Olivo Coffee Culture", ConnectionStatus.INCOMING),
                peer("peer-4", "Vlad Toma", "VT", "#f5f3ff", "#6d28d9",
                        "fmi", "UBB FMI", "Matematica-Informatica", "Anul 3",
                        "Merg la sala in Gheorgheni si alerg in Parcul Central de 3 ori pe saptamana.",
                        "Sport & Miscare", List.of("Coding", "Sala", "Drumetii", "Muzica"),
                        "Parcul Central", ConnectionStatus.INCOMING),
                peer("peer-5", "Elena Rusu", "ER", "#fff1f2", "#be123c",
                        "drept", "UBB Drept", "Drept", "Anul 2",
                        "Caut colegi de invatat la BCU si de iesit la quiz-ul de joi de la Atelier.",
                        "Grup de iesit", List.of("Citit", "Cafea", "Board games", "Filme"),
                        "Atelier Cafe", ConnectionStatus.PENDING),
                peer("peer-6", "Andrei Lazar", "AL", "#fffbeb", "#b45309",
                        "fsega", "UBB FSEGA", "Marketing", "Anul 3",
                        "Lucrez la un mic proiect startup si caut programatori/colegi din campusul FSEGA.",
                        "Proiecte & Hackathon", List.of("Startups", "Cafea", "Muzica", "Voluntariat"),
                        "Yolka", ConnectionStatus.NONE),
                peer("peer-7", "Sofia Luca", "SL", "#ecfdf5", "#047857",
                        "other", "UBB Psihologie", "Psihologie", "Anul 2",
                        "Organizez iesiri in Faget si seri de jocuri in Hasdeu.",
                        "Grup de iesit", List.of("Drumetii", "Board games", "Fotografie", "Voluntariat"),
                        "Parcul Central", ConnectionStatus.NONE),
                peer("peer-8", "Radu Cristea", "RC", "#eff6ff", "#1d4ed8",
                        "fmi", "UBB FMI", "Informatica Romana", "Anul 1",
                        "Nou in Cluj, stau in Hasdeu 14 si vreau sa cunosc oameni din ani mai mari la FMI.",
                        "Iesit la cafea", List.of("Coding", "Gaming", "Cafea", "Filme"),
                        "Sisters Cafe", ConnectionStatus.NONE),
                peer("peer-9", "Bianca Moldovan", "BM", "#fff7ed", "#c2410c",
                        "fsega", "UBB FSEGA", "Finante si Banci", "Anul 2",
                        "Caut parteneri de studiu pentru sesiune si de mers la sala seara.",
                        "Coleg de studiu", List.of("Sala", "Cafea", "Citit", "Drumetii"),
                        "Meron Horea", ConnectionStatus.NONE),
                peer("peer-10", "Stefan Oprea", "SO", "#f5f3ff", "#6d28d9",
                        "drept", "UBB Drept", "Drept", "Anul 3",
                        "Debate, board games si muzica indie. Ne vedem la Bulgakov sau Yolka.",
                        "Grup de iesit", List.of("Board games", "Muzica", "Filme", "Citit"),
                        "Bulgakov Cafe", ConnectionStatus.NONE));
    }

    private List<DirectMessage> defaultMessages() {
        long base = 1_765_000_000_000L;
        return List.of(
                message("m1", "peer-1", "peer", "Salut! Mergi azi la cursul de LFTC de la FSEGA?", "10:42", base + 1),
                message("m2", "peer-1", "me", "Da, plec din Hasdeu cu 24B pe la 11:30. Ne vedem direct la C335?", "10:45", base + 2),
                message("m3", "peer-1", "peer", "Perfect! Ne auzim acolo, poate luam o cafea dupa curs.", "10:47", base + 3),
                message("m4", "peer-2", "peer", "Hei, mai avem nevoie de inca un om in echipa pentru hackathonul de luna asta. Te bagi?", "Ieri", base + 4));
    }

    private StudentPeer peer(
            String id,
            String name,
            String initials,
            String avatarBg,
            String avatarColor,
            String facultyId,
            String facultyLabel,
            String specialization,
            String year,
            String bio,
            String lookingFor,
            List<String> interests,
            String favoriteSpot,
            ConnectionStatus status) {
        StudentPeer entity = StudentPeer.builder()
                .id(id)
                .name(name)
                .initials(initials)
                .avatarBg(avatarBg)
                .avatarColor(avatarColor)
                .facultyId(facultyId)
                .facultyLabel(facultyLabel)
                .specialization(specialization)
                .year(year)
                .bio(bio)
                .lookingFor(lookingFor)
                .favoriteSpot(favoriteSpot)
                .status(status)
                .build();
        entity.setInterests(interests);
        return entity;
    }

    private List<StudentConnection> defaultConnections() {
        long now = 1_765_000_000_000L;
        String me = CommunityService.DEFAULT_PROFILE_ID;
        return List.of(
                connection(me, "peer-1", true, now + 1),
                connection(me, "peer-2", true, now + 2),
                connection("peer-3", me, false, now + 3),
                connection("peer-4", me, false, now + 4),
                connection(me, "peer-5", false, now + 5));
    }

    private StudentConnection connection(
            String requesterId,
            String addresseeId,
            boolean accepted,
            long updatedEpochMs) {
        return StudentConnection.builder()
                .pairKey(StudentConnection.buildPairKey(requesterId, addresseeId))
                .requesterId(requesterId)
                .addresseeId(addresseeId)
                .accepted(accepted)
                .updatedEpochMs(updatedEpochMs)
                .build();
    }

    private void backfillLegacyMessages() {
        List<DirectMessage> modified = messageRepository.findAll().stream()
                .filter(m -> m.getConversationKey() == null
                        || m.getConversationKey().isBlank()
                        || m.getSenderId() == null
                        || m.getSenderId().isBlank())
                .peek(m -> {
                    if (m.getConversationKey() == null || m.getConversationKey().isBlank()) {
                        m.setConversationKey(StudentConnection.buildPairKey(
                                CommunityService.DEFAULT_PROFILE_ID, m.getPeerId()));
                    }
                    if (m.getSenderId() == null || m.getSenderId().isBlank()) {
                        m.setSenderId("me".equals(m.getSender())
                                ? CommunityService.DEFAULT_PROFILE_ID
                                : m.getPeerId());
                    }
                })
                .toList();
        if (!modified.isEmpty()) {
            messageRepository.saveAll(modified);
        }
    }

    private DirectMessage message(
            String id,
            String peerId,
            String sender,
            String text,
            String timestamp,
            long createdEpochMs) {
        String senderId = "me".equals(sender) ? CommunityService.DEFAULT_PROFILE_ID : peerId;
        return DirectMessage.builder()
                .id(id)
                .peerId(peerId)
                .conversationKey(StudentConnection.buildPairKey(CommunityService.DEFAULT_PROFILE_ID, peerId))
                .senderId(senderId)
                .sender(sender)
                .text(text)
                .timestamp(timestamp)
                .createdEpochMs(createdEpochMs)
                .build();
    }
}
