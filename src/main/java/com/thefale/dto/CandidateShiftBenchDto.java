package com.thefale.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class CandidateShiftBenchDto {
    private UUID facilityId;
    private String facilityName;
    private String city;
    private String status;
    private Instant addedAt;
}
