package ro.studentassist.community.model;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "student_peers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentPeer {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(nullable = false, length = 8)
    private String initials;

    @Column(nullable = false, length = 32)
    private String avatarBg;

    @Column(nullable = false, length = 32)
    private String avatarColor;

    @Column(nullable = false, length = 32)
    private String facultyId;

    @Column(nullable = false, length = 64)
    private String facultyLabel;

    @Column(nullable = false, length = 128)
    private String specialization;

    @Column(nullable = false, length = 32)
    private String year;

    @Column(length = 1000)
    private String bio;

    @Column(nullable = false, length = 64)
    private String lookingFor;

    @Column(name = "interests_csv", length = 500)
    private String interestsCsv;

    @Column(length = 128)
    private String favoriteSpot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ConnectionStatus status;

    /** Returns the list of interests parsed from the CSV storage column. */
    public List<String> getInterests() {
        if (interestsCsv == null || interestsCsv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(interestsCsv.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    /** Stores the given list of interests in the CSV storage column. */
    public void setInterests(List<String> interests) {
        if (interests == null || interests.isEmpty()) {
            this.interestsCsv = "";
            return;
        }
        this.interestsCsv = interests.stream()
                .filter(item -> item != null && !item.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining(","));
    }
}
