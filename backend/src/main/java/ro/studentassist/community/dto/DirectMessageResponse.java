package ro.studentassist.community.dto;

import ro.studentassist.community.model.DirectMessage;

public record DirectMessageResponse(
        String id,
        String sender,
        String text,
        String timestamp) {

    /** Converts a DirectMessage entity into its API representation. */
    public static DirectMessageResponse from(DirectMessage message) {
        return new DirectMessageResponse(
                message.getId(),
                message.getSender(),
                message.getText(),
                message.getTimestamp());
    }

    /** Converts a DirectMessage entity into its API representation relative to the viewer ID. */
    public static DirectMessageResponse from(DirectMessage message, String viewerId) {
        String resolvedSender = message.getSenderId() != null
                ? (viewerId.equals(message.getSenderId()) ? "me" : "peer")
                : message.getSender();
        return new DirectMessageResponse(
                message.getId(),
                resolvedSender,
                message.getText(),
                message.getTimestamp());
    }
}
