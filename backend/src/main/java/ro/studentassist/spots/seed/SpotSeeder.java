package ro.studentassist.spots.seed;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import ro.studentassist.spots.model.Spot;
import ro.studentassist.spots.model.SpotComment;
import ro.studentassist.spots.repository.SpotCommentRepository;
import ro.studentassist.spots.repository.SpotRepository;

@Component
@RequiredArgsConstructor
public class SpotSeeder implements ApplicationRunner {

    private final SpotRepository spotRepository;
    private final SpotCommentRepository spotCommentRepository;

    /** Inserts the default Cluj-Napoca student spots and initial comments when the table is empty. */
    @Override
    public void run(ApplicationArguments args) {
        if (spotRepository.count() == 0) {
            spotRepository.saveAll(defaultSpots());
        }
        if (spotCommentRepository.count() == 0) {
            spotCommentRepository.saveAll(defaultComments());
        }
    }

    private List<Spot> defaultSpots() {
        return List.of(
                spot(
                        "spot-meron-horea", "Meron Horea", "cafe", "Cafenea", "Centru / Horea",
                        "Str. Horea 5", 46.77481, 23.5873, "$$",
                        "Cafenea luminoasa cu mese mari la etaj, perfecta pentru lucrat la proiecte intre cursuri.",
                        "10% reducere cu carnetul de student dimineata si Wi-Fi stabil la etaj.",
                        List.of("Wi-Fi bun", "Bun de studiu", "Priza la masa", "Reducere student"),
                        "Ioana M.", "UBB FMI", "2026-12-09", 42, false, true),
                spot(
                        "spot-sisters", "Sisters Cafe", "cafe", "Cafenea", "Centru",
                        "Str. Universitatii 2", 46.76805, 23.58995, "$$",
                        "La 2 minute de Cladirea Centrala UBB, atmosfera calma, muzica chill si cafea de specialitate.",
                        "Ideal cand ai o fereastra de 1 ora intre cursuri la Centrala.",
                        List.of("Bun de studiu", "Wi-Fi bun"),
                        "Andrei P.", "UBB Drept", "2026-12-11", 31, true, false),
                spot(
                        "spot-yolka", "Yolka", "pub", "Pub & Bar", "Piata Unirii",
                        "Piata Unirii 21, Et. 1", 46.77014, 23.59039, "$$",
                        "Unul dintre cele mai populare locuri studentesti de iesit seara, cu vedere directa spre Piata Unirii.",
                        "Mergeti inainte de 20:30 daca vreti masa langa geam vineri seara.",
                        List.of("Grupuri mari", "Deschis tarziu"),
                        "Radu C.", "UBB FMI", "2026-12-08", 54, false, false),
                spot(
                        "spot-bulgakov", "Bulgakov Cafe", "food", "Mancare", "Centru",
                        "Str. Inochentie Micu Klein 17", 46.7671, 23.5883, "$$",
                        "Bistro si pub literar fix langa Cladirea Centrala, cu terasa interioara si portii generoase.",
                        "Meniul zilei la pranz este foarte avantajos si ajungi in 2 minute de la 2/I.",
                        List.of("Buget redus", "Terasa", "Grupuri mari"),
                        "Cristina B.", "UBB Litere", "2026-12-05", 38, false, true),
                spot(
                        "spot-guild-hall", "The Guild Hall", "chill", "Relaxare", "Centru",
                        "Str. Samuil Micu 4", 46.7683, 23.5866, "$",
                        "Hub de board games cu sute de jocuri, mese mari pentru grupe intregi si seri tematice.",
                        "Intrarea de zi este redusa pentru studenti martea si miercurea.",
                        List.of("Board games", "Grupuri mari", "Reducere student", "Buget redus"),
                        "Mihai D.", "UBB FMI", "2026-12-10", 47, false, false),
                spot(
                        "spot-klausen", "Klausen Burger", "pub", "Pub & Bar", "Centru / Central",
                        "Str. Regele Ferdinand 22-26 (Terasa Central)", 46.77276, 23.58941, "$$",
                        "Pub spatios pe acoperisul magazinului Central, cu bere artizanala proprie si burgeri.",
                        "Priveliste panoramica asupra Clujului si mult spatiu pentru grupuri de 8-10 persoane.",
                        List.of("Terasa", "Grupuri mari", "Deschis tarziu"),
                        "Tudor V.", "UBB FSEGA", "2026-12-04", 29, false, false),
                spot(
                        "spot-parcul-central", "Parcul Central Simion Barnutiu", "chill", "Relaxare", "Parcul Central",
                        "Parcul Central, zona Casino", 46.7691, 23.5775, "Gratis",
                        "Cel mai bun loc pentru plimbare, alergat sau stat pe iarba la soare intre laboratoare.",
                        "La 6 minute de mers pe jos din Hasdeu si langa statia de tramvai spre gara.",
                        List.of("Aer liber", "Buget redus"),
                        "Sofia L.", "UBB Psihologie", "2026-12-02", 35, false, false),
                spot(
                        "spot-memo-food", "Casa Studentilor & Bistro Memo", "food", "Mancare", "Hasdeu / Memo",
                        "Piata Lucian Blaga 1-3", 46.76675, 23.58622, "$",
                        "Zona rapida cu mancare gatita, sandwich-uri si covrigi calzi in drum spre cursuri.",
                        "Super rapid daca iei 24B din Memorandumului spre FSEGA.",
                        List.of("Buget redus", "Reducere student"),
                        "George I.", "UBB FMI", "2026-12-07", 24, false, false),
                spot(
                        "spot-olivo", "Olivo Coffee Culture", "study", "Studiu", "Centru / Eroilor",
                        "Bd. Eroilor 7", 46.7697, 23.5919, "$$",
                        "Cafea de specialitate, brunch si colturi linistite pentru lucrat la laptop.",
                        "Foarte aproape de statia Sora; priza langa bancheta din fund.",
                        List.of("Wi-Fi bun", "Bun de studiu", "Priza la masa"),
                        "Bianca M.", "UBB FSEGA", "2026-12-12", 27, false, false),
                spot(
                        "spot-atelier", "Atelier Cafe", "pub", "Pub & Bar", "Centru",
                        "Str. Memorandumului 9", 46.7697, 23.5875, "$",
                        "Decor artistic din carton reciclat, preturi studentesti, concerte live si jam sessions.",
                        "Seara de quiz studentesc e in fiecare joi de la 20:00.",
                        List.of("Buget redus", "Deschis tarziu", "Grupuri mari"),
                        "Stefan O.", "UBB Drept", "2026-12-06", 41, false, false));
    }

    private List<SpotComment> defaultComments() {
        long base = 1_765_000_000_000L;
        return List.of(
                comment("c1", "spot-meron-horea", "Vlad T.", "UBB FMI",
                        "Mesele de langa geam de la etaj au prize duble, super pentru sesiuni de coding.",
                        "Acum 2 zile", base + 1),
                comment("c2", "spot-meron-horea", "Maria S.", "UBB FSEGA",
                        "Batch brew-ul e foarte bun si nu e aglomerat inainte de ora 11.",
                        "Ieri", base + 2),
                comment("c3", "spot-sisters", "Elena R.", "UBB FMI",
                        "Aproape de Centrala, cappuccino cu lapte de ovaz chiar merita.",
                        "Acum 3 zile", base + 3),
                comment("c4", "spot-yolka", "Daria N.", "UBB FSEGA",
                        "Super vibe de weekend, limonada de casa si muzica buna.",
                        "Acum 4 zile", base + 4),
                comment("c5", "spot-guild-hall", "Alex P.", "UBB FMI",
                        "Am jucat Catan si Avalon cu grupa aici dupa examenul de BD, recomand 100%.",
                        "Acum 1 zi", base + 5));
    }

    private Spot spot(
            String id,
            String name,
            String category,
            String categoryLabel,
            String neighborhood,
            String address,
            double latitude,
            double longitude,
            String priceLevel,
            String description,
            String studentTip,
            List<String> tags,
            String recommendedBy,
            String recommendedFaculty,
            String createdAt,
            int upvotes,
            boolean upvotedByMe,
            boolean saved) {
        Spot entity = Spot.builder()
                .id(id)
                .name(name)
                .category(category)
                .categoryLabel(categoryLabel)
                .neighborhood(neighborhood)
                .address(address)
                .latitude(latitude)
                .longitude(longitude)
                .priceLevel(priceLevel)
                .description(description)
                .studentTip(studentTip)
                .recommendedBy(recommendedBy)
                .recommendedFaculty(recommendedFaculty)
                .createdAt(createdAt)
                .upvotes(upvotes)
                .upvotedByMe(upvotedByMe)
                .saved(saved)
                .build();
        entity.setTags(tags);
        return entity;
    }

    private SpotComment comment(
            String id,
            String spotId,
            String author,
            String faculty,
            String text,
            String createdAt,
            long createdEpochMs) {
        return SpotComment.builder()
                .id(id)
                .spotId(spotId)
                .author(author)
                .faculty(faculty)
                .text(text)
                .createdAt(createdAt)
                .createdEpochMs(createdEpochMs)
                .build();
    }
}
