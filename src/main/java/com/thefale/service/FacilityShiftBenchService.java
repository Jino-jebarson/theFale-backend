package com.thefale.service;

import com.thefale.dto.CandidateShiftBenchDto;
import com.thefale.dto.FacilityShiftBenchDto;
import com.thefale.entity.*;
import com.thefale.exception.BadRequestException;
import com.thefale.exception.ForbiddenException;
import com.thefale.exception.ResourceNotFoundException;
import com.thefale.repository.*;
import com.thefale.security.CustomUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FacilityShiftBenchService {
    public static final int PRIORITY_MINUTES = 15;
    private final FacilityShiftBenchRepository benchRepository;
    private final FacilityProfileRepository facilityProfileRepository;
    private final CandidateProfileRepository candidateProfileRepository;
    private final CandidateDocumentRepository candidateDocumentRepository;
    private final ShiftClaimRepository shiftClaimRepository;
    private final LocumShiftRepository locumShiftRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final FacilityService facilityService;

    @Transactional(readOnly = true)
    public List<FacilityShiftBenchDto> getFacilityBench(CustomUserPrincipal principal) {
        FacilityProfile facility = facilityService.getOrCreateFacilityProfile(principal);
        if (!"VERIFIED".equalsIgnoreCase(facility.getKycStatus())) return List.of();
        return benchRepository.findByFacilityIdOrderByCreatedAtDesc(facility.getId()).stream()
                .filter(entry -> "ACTIVE".equals(entry.getStatus()))
                .map(entry -> mapEntry(entry, facility.getId()))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<FacilityShiftBenchDto> getEligiblePastWorkers(CustomUserPrincipal principal) {
        FacilityProfile facility = facilityService.getOrCreateFacilityProfile(principal);
        if (!"VERIFIED".equalsIgnoreCase(facility.getKycStatus())) return List.of();
        List<UUID> completedCandidates = shiftClaimRepository.findCompletedCandidateIdsByFacility(facility.getId());
        List<FacilityShiftBench> existing = benchRepository.findByFacilityIdOrderByCreatedAtDesc(facility.getId());
        Map<UUID, FacilityShiftBench> byCandidate = existing.stream().collect(Collectors.toMap(
                FacilityShiftBench::getCandidateId, entry -> entry, (first, ignored) -> first));

        return completedCandidates.stream().distinct()
                .filter(candidateId -> {
                    FacilityShiftBench entry = byCandidate.get(candidateId);
                    return entry == null || "REMOVED_BY_FACILITY".equals(entry.getStatus());
                })
                .map(candidateProfileRepository::findById)
                .filter(Optional::isPresent)
                .map(Optional::get)
                .filter(candidate -> isCurrentlyEligible(candidate, null))
                .map(candidate -> FacilityShiftBenchDto.builder()
                        .candidateId(candidate.getId())
                        .candidateName(candidate.getName())
                        .profession(candidate.getProfession())
                        .specialty(candidate.getSpecialty())
                        .status("SUGGESTED")
                        .completedShifts(shiftClaimRepository.countCompletedClaimsByFacilityAndCandidate(facility.getId(), candidate.getId()))
                        .ratingAverage(candidate.getShiftRatingAvg() == null ? null : candidate.getShiftRatingAvg().doubleValue())
                        .ratingCount(candidate.getShiftRatingCount())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public FacilityShiftBenchDto addToBench(CustomUserPrincipal principal, UUID candidateId) {
        FacilityProfile facility = facilityService.getOrCreateFacilityProfile(principal);
        if (!"VERIFIED".equalsIgnoreCase(facility.getKycStatus())) {
            throw new ForbiddenException("Complete facility verification before managing a clinician bench.");
        }
        CandidateProfile candidate = candidateProfileRepository.findById(candidateId)
                .orElseThrow(() -> new ResourceNotFoundException("Clinician profile not found"));
        if (shiftClaimRepository.countCompletedClaimsByFacilityAndCandidate(facility.getId(), candidateId) < 1) {
            throw new BadRequestException("You can add clinicians to your bench after they complete a shift at your facility.");
        }
        if (!isCurrentlyEligible(candidate, null)) {
            throw new BadRequestException("This clinician is not currently eligible for shift invitations.");
        }

        FacilityShiftBench entry = benchRepository.findByFacilityIdAndCandidateId(facility.getId(), candidateId).orElse(null);
        if (entry != null && "REMOVED_BY_CANDIDATE".equals(entry.getStatus())) {
            throw new ForbiddenException("This clinician opted out of your bench. They can rejoin from their shift preferences.");
        }
        if (entry != null && "ACTIVE".equals(entry.getStatus())) return mapEntry(entry, facility.getId());
        if (entry == null) {
            entry = FacilityShiftBench.builder().facilityId(facility.getId()).candidateId(candidateId)
                    .createdByUserId(principal.getId()).status("ACTIVE").build();
        } else {
            entry.setStatus("ACTIVE");
            entry.setRemovedAt(null);
            entry.setRemovedByUserId(null);
            entry.setCreatedByUserId(principal.getId());
        }
        entry = benchRepository.save(entry);
        notificationRepository.save(Notification.builder()
                .userId(candidate.getUserId())
                .title("A facility added you to its shift bench")
                .message(facility.getHospitalName() + " added you to its trusted clinician list. You may receive up to 15 minutes of early access to matching shifts. You can remove yourself in shift preferences at any time.")
                .type("SHIFT")
                .actionUrl("/shifts")
                .read(false)
                .build());
        return mapEntry(entry, facility.getId());
    }

    @Transactional
    public void removeFromFacilityBench(CustomUserPrincipal principal, UUID candidateId) {
        FacilityProfile facility = facilityService.getOrCreateFacilityProfile(principal);
        FacilityShiftBench entry = benchRepository.findByFacilityIdAndCandidateId(facility.getId(), candidateId)
                .orElseThrow(() -> new ResourceNotFoundException("Clinician is not on your shift bench"));
        if ("ACTIVE".equals(entry.getStatus())) {
            entry.setStatus("REMOVED_BY_FACILITY");
            entry.setRemovedAt(Instant.now());
            entry.setRemovedByUserId(principal.getId());
            benchRepository.save(entry);
        }
    }

    @Transactional(readOnly = true)
    public List<CandidateShiftBenchDto> getCandidateBench(CustomUserPrincipal principal) {
        CandidateProfile candidate = getCandidate(principal);
        return benchRepository.findByCandidateIdOrderByUpdatedAtDesc(candidate.getId()).stream()
                .map(entry -> {
                    FacilityProfile facility = facilityProfileRepository.findById(entry.getFacilityId()).orElse(null);
                    if (facility == null) return null;
                    return CandidateShiftBenchDto.builder().facilityId(facility.getId())
                            .facilityName(facility.getHospitalName()).city(facility.getCity())
                            .status(entry.getStatus()).addedAt(entry.getCreatedAt()).build();
                }).filter(Objects::nonNull).collect(Collectors.toList());
    }

    @Transactional
    public void candidateRemoveSelf(CustomUserPrincipal principal, UUID facilityId) {
        CandidateProfile candidate = getCandidate(principal);
        FacilityShiftBench entry = benchRepository.findByFacilityIdAndCandidateId(facilityId, candidate.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This facility has not added you to its bench"));
        if ("ACTIVE".equals(entry.getStatus())) {
            entry.setStatus("REMOVED_BY_CANDIDATE");
            entry.setRemovedAt(Instant.now());
            entry.setRemovedByUserId(principal.getId());
            benchRepository.save(entry);
        }
    }

    @Transactional
    public void candidateRejoin(CustomUserPrincipal principal, UUID facilityId) {
        CandidateProfile candidate = getCandidate(principal);
        FacilityShiftBench entry = benchRepository.findByFacilityIdAndCandidateId(facilityId, candidate.getId())
                .orElseThrow(() -> new ResourceNotFoundException("This facility has not added you to its bench"));
        if (!"REMOVED_BY_CANDIDATE".equals(entry.getStatus())) {
            throw new BadRequestException("This bench entry is not opted out.");
        }
        if (!isCurrentlyEligible(candidate, null)) throw new BadRequestException("Complete profile verification before receiving shift bench alerts.");
        entry.setStatus("ACTIVE");
        entry.setRemovedAt(null);
        entry.setRemovedByUserId(null);
        benchRepository.save(entry);
    }

    @Transactional
    public void beginPriorityWindowIfEligible(LocumShift shift) {
        if (shift == null || !"OPEN".equalsIgnoreCase(shift.getStatus()) || shift.getBenchPriorityUntil() != null) return;
        Instant now = Instant.now();
        // Never let the private window consume the shift's existing two-hour claim cutoff.
        if (shift.getStartAt() == null || !shift.getStartAt().isAfter(now.plusSeconds(2 * 60 * 60 + PRIORITY_MINUTES * 60L))) return;
        List<FacilityShiftBench> active = benchRepository.findByFacilityIdAndStatus(shift.getFacilityId(), "ACTIVE");
        boolean hasEligibleBenchMember = active.stream().map(entry -> candidateProfileRepository.findById(entry.getCandidateId()).orElse(null))
                .filter(Objects::nonNull).anyMatch(candidate -> isCurrentlyEligible(candidate, shift));
        if (!hasEligibleBenchMember) return;

        Instant until = now.plusSeconds(PRIORITY_MINUTES * 60L);
        shift.setBenchPriorityUntil(until);
        locumShiftRepository.save(shift);
        FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);
        if (facility == null) return;
        for (FacilityShiftBench entry : active) {
            CandidateProfile candidate = candidateProfileRepository.findById(entry.getCandidateId()).orElse(null);
            if (candidate == null || !isCurrentlyEligible(candidate, shift)) continue;
            notificationRepository.save(Notification.builder().userId(candidate.getUserId())
                    .title("Early access: a facility you worked with posted a shift")
                    .message(facility.getHospitalName() + " posted " + shift.getTitle() + ". You have 15 minutes of early access; claiming remains optional and subject to shift requirements.")
                    .type("SHIFT").actionUrl("/shifts").read(false).build());
        }
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void releasePriorityWindows() {
        Instant now = Instant.now();
        for (LocumShift queuedShift : locumShiftRepository.findByStatusAndBenchPriorityUntilBeforeAndBenchPriorityReleasedAtIsNull("OPEN", now)) {
            LocumShift shift = locumShiftRepository.findByIdWithLock(queuedShift.getId()).orElse(null);
            if (shift == null || !"OPEN".equalsIgnoreCase(shift.getStatus())
                    || shift.getBenchPriorityReleasedAt() != null || shift.getBenchPriorityUntil() == null
                    || shift.getBenchPriorityUntil().isAfter(now)) continue;
            FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);
            if (facility != null && (shift.isUrgent() || (shift.getSurgeRatePerHour() != null && shift.getSurgeRatePerHour().signum() > 0))) {
                Set<UUID> benchIds = benchRepository.findByFacilityIdAndStatus(facility.getId(), "ACTIVE").stream()
                        .map(FacilityShiftBench::getCandidateId).collect(Collectors.toSet());
                for (CandidateProfile candidate : candidateProfileRepository.findAll()) {
                    if (benchIds.contains(candidate.getId()) || !isCurrentlyEligible(candidate, shift)) continue;
                    if (candidate.getCity() == null || facility.getCity() == null || !candidate.getCity().equalsIgnoreCase(facility.getCity())) continue;
                    notificationRepository.save(Notification.builder().userId(candidate.getUserId())
                            .title("Urgent shift is now open")
                            .message(facility.getHospitalName() + " posted " + shift.getTitle() + " in " + facility.getCity() + ". Early access has ended; review the details and claim if eligible.")
                            .type("SHIFT_URGENT").actionUrl("/shifts").read(false).build());
                }
            }
            shift.setBenchPriorityReleasedAt(now);
            locumShiftRepository.save(shift);
        }
    }

    public boolean hasActiveBenchAccess(UUID facilityId, UUID candidateId) {
        return benchRepository.existsByFacilityIdAndCandidateIdAndStatus(facilityId, candidateId, "ACTIVE");
    }

    public boolean isCurrentlyEligible(CandidateProfile candidate, LocumShift shift) {
        if (candidate == null || candidate.getUserId() == null || !"VERIFIED".equalsIgnoreCase(candidate.getKycStatus())) return false;
        if (candidate.getShiftAccessBlockedUntil() != null && candidate.getShiftAccessBlockedUntil().isAfter(Instant.now())) return false;
        User user = userRepository.findById(candidate.getUserId()).orElse(null);
        if (user == null || "STUDENT".equalsIgnoreCase(user.getCandidateLevel())) return false;
        if (shift == null) return true;
        try {
            ShiftRules.checkEligibility(candidate, shift.getDetails(), candidateDocumentRepository.findByCandidateId(candidate.getId()));
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private CandidateProfile getCandidate(CustomUserPrincipal principal) {
        return candidateProfileRepository.findByUserId(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate profile not found"));
    }

    private FacilityShiftBenchDto mapEntry(FacilityShiftBench entry, UUID facilityId) {
        CandidateProfile candidate = candidateProfileRepository.findById(entry.getCandidateId()).orElse(null);
        if (candidate == null) return null;
        return FacilityShiftBenchDto.builder().candidateId(candidate.getId()).candidateName(candidate.getName())
                .profession(candidate.getProfession()).specialty(candidate.getSpecialty()).status(entry.getStatus())
                .completedShifts(shiftClaimRepository.countCompletedClaimsByFacilityAndCandidate(facilityId, candidate.getId()))
                .ratingAverage(candidate.getShiftRatingAvg() == null ? null : candidate.getShiftRatingAvg().doubleValue())
                .ratingCount(candidate.getShiftRatingCount()).addedAt(entry.getCreatedAt()).build();
    }
}
