package ro.studentassist.community.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import ro.studentassist.community.model.StudentProfile;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, String> {
}
