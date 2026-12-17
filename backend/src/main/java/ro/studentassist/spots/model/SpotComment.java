package ro.studentassist.spots.model;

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
        name = "spot_comments",
        indexes = {
                @Index(name = "idx_spot_comments_spot", columnList = "spot_id")
        })
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SpotComment {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(name = "spot_id", nullable = false, length = 64)
    private String spotId;

    @Column(nullable = false, length = 128)
    private String author;

    @Column(nullable = false, length = 128)
    private String faculty;

    @Column(nullable = false, length = 1000)
    private String text;

    @Column(nullable = false, length = 32)
    private String createdAt;

    @Column(nullable = false)
    private long createdEpochMs;
}
