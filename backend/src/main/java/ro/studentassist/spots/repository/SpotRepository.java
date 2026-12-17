package ro.studentassist.spots.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.spots.model.Spot;

public interface SpotRepository extends JpaRepository<Spot, String> {
}
