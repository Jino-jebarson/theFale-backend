package com.thefale.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class FacilityShiftBenchDto {
    private UUID candidateId;
    private String candidateName;
    private String profession;
    private String specialty;
    private String status;
    private Long completedShifts;
    private Double ratingAverage;
    private Integer ratingCount;
    private Instant addedAt;
}
