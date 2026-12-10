package com.thefale.repository;

import com.thefale.entity.FacilityShiftBench;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FacilityShiftBenchRepository extends JpaRepository<FacilityShiftBench, UUID> {
    List<FacilityShiftBench> findByFacilityIdOrderByCreatedAtDesc(UUID facilityId);
    List<FacilityShiftBench> findByCandidateIdOrderByUpdatedAtDesc(UUID candidateId);
    List<FacilityShiftBench> findByFacilityIdAndStatus(UUID facilityId, String status);
    Optional<FacilityShiftBench> findByFacilityIdAndCandidateId(UUID facilityId, UUID candidateId);
    boolean existsByFacilityIdAndCandidateIdAndStatus(UUID facilityId, UUID candidateId, String status);
}
