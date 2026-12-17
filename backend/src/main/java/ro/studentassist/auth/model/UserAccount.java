package ro.studentassist.auth.model;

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
@Table(name = "user_accounts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAccount {

    @Id
    @Column(nullable = false, length = 64)
    private String id;

    @Column(nullable = false, unique = true, length = 160)
    private String email;

    @Column(nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(nullable = false, length = 32)
    private String facultyId;

    @Column(nullable = false, length = 64)
    private String facultyLabel;

    @Column(nullable = false, length = 128)
    private String specialization;

    @Column(nullable = false, length = 32)
    private String year;

    @Column(name = "group_code", length = 32)
    private String groupCode;

    @Column(nullable = false, length = 32)
    private String createdAt;
}
