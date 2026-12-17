package ro.studentassist.community.dto;

import java.util.List;

import ro.studentassist.community.model.ConnectionStatus;
import ro.studentassist.community.model.StudentPeer;

public record StudentPeerResponse(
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
        List<String> commonInterests,
        int matchScore,
        String favoriteSpot,
        String status) {

    /** Converts a StudentPeer entity and computed match metadata into its API representation. */
    public static StudentPeerResponse from(
            StudentPeer peer,
            List<String> commonInterests,
            int matchScore) {
        return from(peer, commonInterests, matchScore, peer.getStatus());
    }

    /** Converts a StudentPeer entity with an explicit per-viewer ConnectionStatus into its API representation. */
    public static StudentPeerResponse from(
            StudentPeer peer,
            List<String> commonInterests,
            int matchScore,
            ConnectionStatus status) {
        return new StudentPeerResponse(
                peer.getId(),
                peer.getName(),
                peer.getInitials(),
                peer.getAvatarBg(),
                peer.getAvatarColor(),
                peer.getFacultyId(),
                peer.getFacultyLabel(),
                peer.getSpecialization(),
                peer.getYear(),
                peer.getBio(),
                peer.getLookingFor(),
                peer.getInterests(),
                commonInterests,
                matchScore,
                peer.getFavoriteSpot(),
                status.toApiValue());
    }
}
