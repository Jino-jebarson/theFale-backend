package com.thefale.controller;

import com.thefale.dto.ApiResponse;
import com.thefale.dto.CandidateShiftBenchDto;
import com.thefale.dto.FacilityShiftBenchDto;
import com.thefale.security.CustomUserPrincipal;
import com.thefale.service.FacilityShiftBenchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class FacilityShiftBenchController {
    private final FacilityShiftBenchService service;

    @GetMapping("/api/v1/facility/shift-bench")
    @PreAuthorize("hasRole('FACILITY')")
    public ResponseEntity<ApiResponse<List<FacilityShiftBenchDto>>> getBench(@AuthenticationPrincipal CustomUserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(service.getFacilityBench(principal)));
    }

    @GetMapping("/api/v1/facility/shift-bench/suggestions")
    @PreAuthorize("hasRole('FACILITY')")
    public ResponseEntity<ApiResponse<List<FacilityShiftBenchDto>>> getSuggestions(@AuthenticationPrincipal CustomUserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(service.getEligiblePastWorkers(principal)));
    }

    @PostMapping("/api/v1/facility/shift-bench/{candidateId}")
    @PreAuthorize("hasRole('FACILITY')")
    public ResponseEntity<ApiResponse<FacilityShiftBenchDto>> add(@AuthenticationPrincipal CustomUserPrincipal principal, @PathVariable UUID candidateId) {
        return ResponseEntity.ok(ApiResponse.success("Clinician added to your shift bench and notified", service.addToBench(principal, candidateId)));
    }

    @DeleteMapping("/api/v1/facility/shift-bench/{candidateId}")
    @PreAuthorize("hasRole('FACILITY')")
    public ResponseEntity<ApiResponse<Void>> remove(@AuthenticationPrincipal CustomUserPrincipal principal, @PathVariable UUID candidateId) {
        service.removeFromFacilityBench(principal, candidateId);
        return ResponseEntity.ok(ApiResponse.success("Clinician removed from your shift bench"));
    }

    @GetMapping("/api/v1/candidate/shift-bench")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<ApiResponse<List<CandidateShiftBenchDto>>> getCandidateBenches(@AuthenticationPrincipal CustomUserPrincipal principal) {
        return ResponseEntity.ok(ApiResponse.success(service.getCandidateBench(principal)));
    }

    @DeleteMapping("/api/v1/candidate/shift-bench/{facilityId}")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<ApiResponse<Void>> removeSelf(@AuthenticationPrincipal CustomUserPrincipal principal, @PathVariable UUID facilityId) {
        service.candidateRemoveSelf(principal, facilityId);
        return ResponseEntity.ok(ApiResponse.success("You have left this facility's shift bench. It will no longer send you early-access alerts."));
    }

    @PutMapping("/api/v1/candidate/shift-bench/{facilityId}/rejoin")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<ApiResponse<Void>> rejoin(@AuthenticationPrincipal CustomUserPrincipal principal, @PathVariable UUID facilityId) {
        service.candidateRejoin(principal, facilityId);
        return ResponseEntity.ok(ApiResponse.success("You have rejoined this facility's shift bench"));
    }
}
