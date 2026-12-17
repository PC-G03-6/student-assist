package ro.studentassist.community.dto;

import java.util.List;

public record ConnectionsSummaryResponse(
        List<StudentPeerResponse> incoming,
        List<StudentPeerResponse> connected,
        List<StudentPeerResponse> pending) {
}
