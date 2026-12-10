package com.thefale.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "facility_shift_bench", uniqueConstraints =
        @UniqueConstraint(name = "uq_facility_shift_bench_facility_candidate", columnNames = {"facility_id", "candidate_id"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FacilityShiftBench {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "facility_id", nullable = false)
    private UUID facilityId;

    @Column(name = "candidate_id", nullable = false)
    private UUID candidateId;

    @Builder.Default
    @Column(nullable = false, length = 32)
    private String status = "ACTIVE"; // ACTIVE, REMOVED_BY_FACILITY, REMOVED_BY_CANDIDATE

    @Column(name = "created_by_user_id")
    private UUID createdByUserId;

    @Column(name = "removed_by_user_id")
    private UUID removedByUserId;

    @Column(name = "removed_at")
    private Instant removedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
