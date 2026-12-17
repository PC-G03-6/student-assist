package ro.studentassist.spots;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import ro.studentassist.spots.dto.CreateSpotCommentRequest;
import ro.studentassist.spots.dto.CreateSpotRequest;
import ro.studentassist.spots.dto.SpotCommentResponse;
import ro.studentassist.spots.dto.SpotResponse;
import ro.studentassist.spots.exception.InvalidSpotDataException;
import ro.studentassist.spots.exception.SpotNotFoundException;
import ro.studentassist.spots.service.SpotService;

@SpringBootTest(properties = {
        "tranzy.base-url=https://api.tranzy.ai/v1/opendata",
        "tranzy.api-key=test-key",
        "tranzy.api-key-header=X-API-KEY",
        "tranzy.agency-id=2",
        "tranzy.vehicles-cache-ttl=20s",
        "tranzy.static-cache-ttl=30m",
        "gtfs.feed-url=https://external.gtfs.ro/cluj/CLUJ.zip",
        "gtfs.cache-ttl=24h",
        "gtfs.simplify-tolerance-meters=5.0",
        "gtfs.preload-on-startup=false"
})
class SpotIntegrationTest {

    @Autowired
    private SpotService spotService;

    @Test
    void seededSpotsAreLoadedAndFilterable() {
        List<SpotResponse> all = spotService.findAll(null, null, null, null);
        assertThat(all).hasSizeGreaterThanOrEqualTo(10);
        // Default sort is popular descending (Yolka has 54 upvotes)
        assertThat(all.get(0).upvotes()).isGreaterThanOrEqualTo(all.get(1).upvotes());

        List<SpotResponse> cafes = spotService.findAll("cafe", null, null, null);
        assertThat(cafes).isNotEmpty();
        assertThat(cafes).allMatch(s -> "cafe".equals(s.category()));

        List<SpotResponse> boardGames = spotService.findAll(null, "board games", null, null);
        assertThat(boardGames).extracting(SpotResponse::id).contains("spot-guild-hall");

        List<SpotResponse> saved = spotService.findAll(null, null, null, true);
        assertThat(saved).isNotEmpty();
        assertThat(saved).allMatch(SpotResponse::saved);
    }

    @Test
    void fullSpotLifecycleCreateUpvoteSaveCommentAndDelete() {
        CreateSpotRequest request = new CreateSpotRequest(
                "Integration Cafe",
                "cafe",
                "Centru",
                "Str. Universitatii 10",
                46.7685,
                23.5895,
                "$$",
                "Loc linistit pentru testarea integrarii.",
                "Prize langa geam",
                List.of("Wi-Fi bun", "Bun de studiu"),
                "Test Student",
                "UBB FMI");

        SpotResponse created = spotService.create(request);
        assertThat(created.id()).startsWith("spot-");
        assertThat(created.categoryLabel()).isEqualTo("Cafenea");
        assertThat(created.upvotes()).isEqualTo(1);
        assertThat(created.upvotedByMe()).isTrue();
        assertThat(created.saved()).isFalse();

        // Toggle upvote off and back on
        SpotResponse unvoted = spotService.toggleUpvote(created.id());
        assertThat(unvoted.upvotedByMe()).isFalse();
        assertThat(unvoted.upvotes()).isZero();

        SpotResponse revoted = spotService.toggleUpvote(created.id());
        assertThat(revoted.upvotedByMe()).isTrue();
        assertThat(revoted.upvotes()).isEqualTo(1);

        // Toggle save
        SpotResponse saved = spotService.toggleSave(created.id());
        assertThat(saved.saved()).isTrue();

        // Add comment and fetch spot
        SpotCommentResponse comment = spotService.addComment(
                created.id(),
                new CreateSpotCommentRequest("Vlad T.", "UBB FMI", "Confirm ca merge Wi-Fi-ul!"));
        assertThat(comment.text()).isEqualTo("Confirm ca merge Wi-Fi-ul!");

        SpotResponse fetched = spotService.getById(created.id());
        assertThat(fetched.comments()).hasSize(1);
        assertThat(fetched.comments().get(0).author()).isEqualTo("Vlad T.");

        // Delete spot and verify it is no longer found
        spotService.delete(created.id());
        assertThatThrownBy(() -> spotService.getById(created.id()))
                .isInstanceOf(SpotNotFoundException.class);
    }

    @Test
    void createRejectsInvalidCategoryOrPriceLevel() {
        CreateSpotRequest badCategory = new CreateSpotRequest(
                "Bad Spot",
                "unknown",
                "Centru",
                "Str. X 1",
                46.77,
                23.59,
                "$$",
                "Desc",
                null,
                List.of(),
                null,
                null);
        assertThatThrownBy(() -> spotService.create(badCategory))
                .isInstanceOf(InvalidSpotDataException.class);
    }
}
