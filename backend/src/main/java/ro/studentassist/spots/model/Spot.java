package ro.studentassist.spots.model;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "spots")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Spot {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(nullable = false, length = 64)
    private String categoryLabel;

    @Column(nullable = false, length = 128)
    private String neighborhood;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false, length = 16)
    private String priceLevel;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(length = 500)
    private String studentTip;

    @Column(name = "tags_csv", length = 500)
    private String tagsCsv;

    @Column(nullable = false, length = 128)
    private String recommendedBy;

    @Column(nullable = false, length = 128)
    private String recommendedFaculty;

    @Column(nullable = false, length = 32)
    private String createdAt;

    @Column(nullable = false)
    private int upvotes;

    @Column(nullable = false)
    private boolean upvotedByMe;

    @Column(nullable = false)
    private boolean saved;

    /** Returns the list of tags parsed from the CSV storage column. */
    public List<String> getTags() {
        if (tagsCsv == null || tagsCsv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tagsCsv.split(","))
                .map(String::trim)
                .filter(tag -> !tag.isEmpty())
                .toList();
    }

    /** Stores the given list of tags in the CSV storage column. */
    public void setTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            this.tagsCsv = "";
            return;
        }
        this.tagsCsv = tags.stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.joining(","));
    }
}
