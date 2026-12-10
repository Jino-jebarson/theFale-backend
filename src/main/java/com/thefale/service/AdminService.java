package com.thefale.service;

import com.thefale.dto.*;
import com.thefale.entity.*;
import com.thefale.exception.BadRequestException;
import com.thefale.exception.ResourceNotFoundException;
import com.thefale.repository.*;
import com.thefale.security.CustomUserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final CandidateProfileRepository candidateProfileRepository;
    private final FacilityProfileRepository facilityProfileRepository;
    private final JobPostingRepository jobPostingRepository;
    private final ShiftClaimRepository shiftClaimRepository;
    private final LocumShiftRepository locumShiftRepository;
    private final FacilityWalletRepository facilityWalletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final StudentUpgradeRequestRepository studentUpgradeRequestRepository;
    private final CandidateLevelHistoryRepository candidateLevelHistoryRepository;
    private final HuddlePostRepository huddlePostRepository;
    private final HuddleFlagRepository huddleFlagRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final AuditEventRepository auditEventRepository;
    private final AuditLogService auditLogService;
    private final JobApplicationRepository jobApplicationRepository;
    private final CandidateDocumentRepository candidateDocumentRepository;
    private final FacilityDocumentRepository facilityDocumentRepository;
    private final HuddleService huddleService;
    private final MentorApplicationRepository mentorApplicationRepository;
    private final ShiftManagementService shiftManagementService;
    private final PlatformSettingRepository platformSettingRepository;
    private final CandidatePayoutMethodRepository candidatePayoutMethodRepository;

    @Transactional(readOnly = true)
    public AdminDashboardMetricsDto getDashboardMetrics() {
        long pendingCandidates = getCandidates("PENDING").size();
        long verifiedCandidates = candidateProfileRepository.countByKycStatus("VERIFIED");
        long totalCandidates = candidateProfileRepository.count();

        long pendingFacilities = facilityProfileRepository.countByKycStatus("PENDING");
        long verifiedFacilities = facilityProfileRepository.countByKycStatus("VERIFIED");
        long totalFacilities = facilityProfileRepository.count();

        long pendingPostings = jobPostingRepository.countByStatus("PENDING_APPROVAL");
        long activePostings = jobPostingRepository.countByStatus("OPEN");
        long totalPostings = jobPostingRepository.count();

        long pendingApplications = jobApplicationRepository.countByStatus("UNDER_ADMIN_SCREENING");
        long shortlistedApplications = jobApplicationRepository.countByStatus("SHORTLISTED")
                + jobApplicationRepository.countByStatus("INTERVIEW")
                + jobApplicationRepository.countByStatus("OFFERED")
                + jobApplicationRepository.countByStatus("HIRED");
        long totalApplications = jobApplicationRepository.count();

        long pendingPayouts = shiftClaimRepository.countByPayoutStatus("PENDING_DISBURSEMENT");
        long flaggedHuddlePosts = huddlePostRepository.findFlaggedPosts().size();
        long upgradeRequests = studentUpgradeRequestRepository.findByStatus("PENDING").size();

        Map<String, Long> cadre = candidateProfileRepository.findAll().stream()
                .filter(c -> c.getProfession() != null && !c.getProfession().isBlank())
                .collect(Collectors.groupingBy(CandidateProfile::getProfession, Collectors.counting()));

        // Dynamic SLA Turnaround calculation from real database submissions
        List<Double> turnaroundHoursList = new ArrayList<>();
        int onTimeCount = 0;

        List<CandidateProfile> allCandidates = candidateProfileRepository.findAll();
        for (CandidateProfile c : allCandidates) {
            if (c.getCreatedAt() != null) {
                if (!"PENDING".equalsIgnoreCase(c.getKycStatus()) && c.getUpdatedAt() != null) {
                    double hours = Math.max(0.1, java.time.Duration.between(c.getCreatedAt(), c.getUpdatedAt()).toMinutes() / 60.0);
                    turnaroundHoursList.add(hours);
                    if (hours <= 24.0) onTimeCount++;
                } else if ("PENDING".equalsIgnoreCase(c.getKycStatus())) {
                    double currentWaitingHours = Math.max(0.1, java.time.Duration.between(c.getCreatedAt(), java.time.Instant.now()).toMinutes() / 60.0);
                    turnaroundHoursList.add(currentWaitingHours);
                    if (currentWaitingHours <= 24.0) onTimeCount++;
                }
            }
        }

        List<FacilityProfile> allFacilities = facilityProfileRepository.findAll();
        for (FacilityProfile f : allFacilities) {
            if (f.getCreatedAt() != null) {
                if (f.getVerifiedAt() != null) {
                    double hours = Math.max(0.1, java.time.Duration.between(f.getCreatedAt(), f.getVerifiedAt()).toMinutes() / 60.0);
                    turnaroundHoursList.add(hours);
                    if (hours <= 24.0) onTimeCount++;
                } else if (!"PENDING".equalsIgnoreCase(f.getKycStatus()) && f.getUpdatedAt() != null) {
                    double hours = Math.max(0.1, java.time.Duration.between(f.getCreatedAt(), f.getUpdatedAt()).toMinutes() / 60.0);
                    turnaroundHoursList.add(hours);
                    if (hours <= 24.0) onTimeCount++;
                } else if ("PENDING".equalsIgnoreCase(f.getKycStatus())) {
                    double currentWaitingHours = Math.max(0.1, java.time.Duration.between(f.getCreatedAt(), java.time.Instant.now()).toMinutes() / 60.0);
                    turnaroundHoursList.add(currentWaitingHours);
                    if (currentWaitingHours <= 24.0) onTimeCount++;
                }
            }
        }

        List<StudentUpgradeRequest> allUpgrades = studentUpgradeRequestRepository.findAll();
        for (StudentUpgradeRequest u : allUpgrades) {
            if (u.getCreatedAt() != null) {
                if (u.getReviewedAt() != null) {
                    double hours = Math.max(0.1, java.time.Duration.between(u.getCreatedAt(), u.getReviewedAt()).toMinutes() / 60.0);
                    turnaroundHoursList.add(hours);
                    if (hours <= 24.0) onTimeCount++;
                } else if ("PENDING".equalsIgnoreCase(u.getStatus())) {
                    double currentWaitingHours = Math.max(0.1, java.time.Duration.between(u.getCreatedAt(), java.time.Instant.now()).toMinutes() / 60.0);
                    turnaroundHoursList.add(currentWaitingHours);
                    if (currentWaitingHours <= 24.0) onTimeCount++;
                }
            }
        }

        double dynamicTurnaround = 0.0;
        double dynamicOnTimePct = 100.0;
        if (!turnaroundHoursList.isEmpty()) {
            double sum = turnaroundHoursList.stream().mapToDouble(Double::doubleValue).sum();
            dynamicTurnaround = Math.round((sum / turnaroundHoursList.size()) * 10.0) / 10.0;
            dynamicOnTimePct = Math.round(((double) onTimeCount / turnaroundHoursList.size()) * 1000.0) / 10.0;
        }

        return AdminDashboardMetricsDto.builder()
                .pendingCandidateKycCount(pendingCandidates)
                .verifiedCandidatesCount(verifiedCandidates)
                .totalCandidatesCount(totalCandidates)
                .pendingFacilityKycCount(pendingFacilities)
                .verifiedFacilitiesCount(verifiedFacilities)
                .totalFacilitiesCount(totalFacilities)
                .pendingPostingsCount(pendingPostings)
                .activePostingsCount(activePostings)
                .totalPostingsCount(totalPostings)
                .pendingApplicationsCount(pendingApplications)
                .shortlistedApplicationsCount(shortlistedApplications)
                .totalApplicationsCount(totalApplications)
                .pendingShiftPayoutsCount(pendingPayouts)
                .flaggedHuddlePostsCount(flaggedHuddlePosts)
                .studentUpgradeRequestsCount(upgradeRequests)
                .slaTurnaroundHours(dynamicTurnaround)
                .slaOnTimePercentage(dynamicOnTimePct)
                .cadreBreakdown(cadre)
                .build();
    }

    @Transactional(readOnly = true)
    public List<CandidateProfileDto> getCandidates(String status) {
        return candidateProfileRepository.findAll().stream()
                .map(this::mapCandidateToDto)
                .filter(dto -> status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                        || status.trim().equalsIgnoreCase(dto.getKycStatus()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<CandidateProfileDto> getPendingCandidates() {
        return getCandidates(null);
    }

    @Transactional
    public CandidateProfileDto reviewCandidateKyc(CustomUserPrincipal principal, UUID candidateId, AdminKycReviewRequest request) {
        CandidateProfile candidate = candidateProfileRepository.findById(candidateId)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate profile not found"));

        boolean approved = "APPROVE".equalsIgnoreCase(request.getAction());
        User user = userRepository.findById(candidate.getUserId()).orElse(null);
        boolean student = user != null && "STUDENT".equalsIgnoreCase(user.getCandidateLevel());
        if (approved) {
            List<CandidateDocument> documents = candidateDocumentRepository.findByCandidateId(candidateId);
            if (!CandidateKycRequirements.requiredDocumentsApproved(student, documents, candidate.getUniversityRegNo())) {
                throw new BadRequestException("Approve all required candidate documents before issuing the verified seal.");
            }
        } else {
            Set<String> requiredTypes = student
                    ? Set.of("STUDENT_ID", "BONAFIDE")
                    : Set.of("ID_PROOF", "REGISTRATION_CERTIFICATE", "DEGREE_CERTIFICATE");
            String notes = request.getNotes() == null || request.getNotes().isBlank()
                    ? "Please re-upload the required verification documents." : request.getNotes().trim();
            candidateDocumentRepository.findByCandidateId(candidateId).stream()
                    .filter(document -> document.getDocumentType() != null
                            && requiredTypes.contains(document.getDocumentType().trim().toUpperCase()))
                    .forEach(document -> {
                        document.setVerified(false);
                        document.setReviewStatus("REJECTED");
                        document.setReviewNotes(notes);
                        document.setReviewedAt(Instant.now());
                        document.setReviewedBy(principal.getId());
                        candidateDocumentRepository.save(document);
                    });
            candidate.setKycNotes(notes);
        }
        candidate.setKycStatus(approved ? "VERIFIED" : "REJECTED");
        candidate.setVerifiedAt(approved ? Instant.now() : null);
        if (approved) candidate.setKycNotes(null);
        CandidateProfile saved = candidateProfileRepository.save(candidate);

        // Notify Candidate
        Notification notif = Notification.builder()
                .userId(candidate.getUserId())
                .title("KYC Verification: " + candidate.getKycStatus())
                .message(approved ? "Your council credentials have been verified by FALE Compliance." :
                        "Your verification requires attention: " + request.getNotes())
                .type("KYC")
                .actionUrl("/profile")
                .read(false)
                .build();
        notificationRepository.save(notif);

        auditLogService.logEvent(principal.getId(), "ADMIN_CANDIDATE_KYC_REVIEWED", "CandidateProfile", saved.getId().toString(), null);

        return mapCandidateToDto(saved);
    }

    @Transactional
    public CandidateDocumentDto reviewCandidateDocument(CustomUserPrincipal principal, UUID candidateId, UUID documentId, AdminKycReviewRequest request) {
        CandidateProfile candidate = candidateProfileRepository.findById(candidateId)
                .orElseThrow(() -> new ResourceNotFoundException("Candidate profile not found"));
        CandidateDocument document = candidateDocumentRepository.findById(documentId)
                .filter(item -> item.getCandidateId().equals(candidateId))
                .orElseThrow(() -> new ResourceNotFoundException("Candidate document not found"));

        boolean approved = "APPROVE".equalsIgnoreCase(request.getAction());
        String notes = request.getNotes() == null ? null : request.getNotes().trim();
        if (!approved && (notes == null || notes.isBlank())) {
            throw new BadRequestException("A reason is required when rejecting a document.");
        }

        document.setVerified(approved);
        document.setReviewStatus(approved ? "VERIFIED" : "REJECTED");
        document.setReviewNotes(approved ? null : notes);
        document.setReviewedAt(Instant.now());
        document.setReviewedBy(principal.getId());
        CandidateDocument saved = candidateDocumentRepository.save(document);
        if (!approved) {
            User user = userRepository.findById(candidate.getUserId()).orElse(null);
            boolean student = user != null && "STUDENT".equalsIgnoreCase(user.getCandidateLevel());
            candidate.setKycStatus(CandidateKycRequirements.hasRequiredDocuments(student,
                    candidateDocumentRepository.findByCandidateId(candidateId), candidate.getUniversityRegNo())
                    ? "PENDING" : "DOCUMENTS_REQUIRED");
            candidate.setVerifiedAt(null);
            candidateProfileRepository.save(candidate);
        }

        String title = approved ? "Document approved" : "Document needs a new upload";
        String message = approved
                ? saved.getOriginalFileName() + " has been verified by the FALE team."
                : saved.getOriginalFileName() + " needs a new upload: " + notes;
        notificationRepository.save(Notification.builder()
                .userId(candidate.getUserId())
                .title(title)
                .message(message)
                .type("KYC")
                .actionUrl("/profile")
                .read(false)
                .build());

        auditLogService.logEvent(principal.getId(), approved ? "ADMIN_CANDIDATE_DOCUMENT_APPROVED" : "ADMIN_CANDIDATE_DOCUMENT_REJECTED",
                "CandidateDocument", saved.getId().toString(), Map.<String, Object>of("candidateId", candidateId.toString(), "documentType", saved.getDocumentType(), "notes", notes == null ? "" : notes));

        return CandidateDocumentDto.builder()
                .id(saved.getId())
                .documentType(saved.getDocumentType())
                .originalFileName(saved.getOriginalFileName())
                .fileUrl(saved.getFileUrl())
                .fileSizeBytes(saved.getFileSizeBytes())
                .mimeType(saved.getMimeType())
                .verified(saved.isVerified())
                .reviewStatus(saved.getReviewStatus())
                .reviewNotes(saved.getReviewNotes())
                .reviewedAt(saved.getReviewedAt())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<StudentUpgradeRequest> getPendingUpgrades() {
        return studentUpgradeRequestRepository.findByStatus("PENDING");
    }

    @Transactional
    public void reviewStudentUpgrade(CustomUserPrincipal principal, UUID requestId, AdminKycReviewRequest request) {
        StudentUpgradeRequest upgrade = studentUpgradeRequestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Upgrade request not found"));

        CandidateProfile candidate = candidateProfileRepository.findById(upgrade.getCandidateId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate profile not found"));

        User user = userRepository.findById(candidate.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        boolean approved = "APPROVE".equalsIgnoreCase(request.getAction());
        upgrade.setStatus(approved ? "APPROVED" : "REJECTED");
        upgrade.setAdminNotes(request.getNotes());
        upgrade.setReviewedAt(Instant.now());
        studentUpgradeRequestRepository.save(upgrade);

        if (approved) {
            String fromLevel = user.getCandidateLevel();
            user.setCandidateLevel("PROFESSIONAL");
            userRepository.save(user);

            candidate.setQualification(upgrade.getQualification());
            candidate.setCouncil(upgrade.getCouncil());
            candidate.setRegNumber(upgrade.getRegNumber());
            candidate.setKycStatus("VERIFIED");
            candidate.setVerifiedAt(Instant.now());
            candidateProfileRepository.save(candidate);

            // Level History Audit Trail
            CandidateLevelHistory history = CandidateLevelHistory.builder()
                    .candidateId(candidate.getId())
                    .fromLevel(fromLevel)
                    .toLevel("PROFESSIONAL")
                    .changedBy(principal.getId())
                    .reason("Approved graduation credentials: " + upgrade.getCouncil() + " (" + upgrade.getRegNumber() + ")")
                    .build();
            candidateLevelHistoryRepository.save(history);
        }

        Notification notif = Notification.builder()
                .userId(user.getId())
                .title("Student Graduate Upgrade: " + upgrade.getStatus())
                .message(approved ? "Congratulations! Your graduation upgrade has been approved. You now have full access to locum shift claims and permanent clinical roles." :
                        "Your graduation upgrade was not approved: " + request.getNotes())
                .type("UPGRADE")
                .actionUrl("/profile")
                .read(false)
                .build();
        notificationRepository.save(notif);

        auditLogService.logEvent(principal.getId(), "ADMIN_STUDENT_UPGRADE_REVIEWED", "StudentUpgradeRequest", requestId.toString(), null);
    }

    @Transactional(readOnly = true)
    public List<FacilityProfileDto> getFacilities(String status) {
        List<FacilityProfile> list;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            list = facilityProfileRepository.findAll();
        } else {
            list = facilityProfileRepository.findByKycStatus(status.trim().toUpperCase());
        }
        return list.stream()
                .map(this::mapFacilityToDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<FacilityProfileDto> getPendingFacilities() {
        return getFacilities(null);
    }

    @Transactional
    public FacilityProfileDto reviewFacilityKyc(CustomUserPrincipal principal, UUID facilityId, AdminKycReviewRequest request) {
        FacilityProfile facility = facilityProfileRepository.findById(facilityId)
                .orElseThrow(() -> new ResourceNotFoundException("Facility profile not found"));

        boolean approved = "APPROVE".equalsIgnoreCase(request.getAction());
        List<FacilityDocument> documents = facilityDocumentRepository.findByFacilityId(facilityId);
        String notes = request.getNotes() == null ? null : request.getNotes().trim();
        if (approved) {
            boolean hasRegistration = documents.stream().anyMatch(document ->
                    "FACILITY_REGISTRATION".equalsIgnoreCase(document.getDocumentType())
                            && !"REJECTED".equalsIgnoreCase(document.getReviewStatus()));
            if (!hasRegistration) {
                throw new BadRequestException("Upload a facility registration or licence document before approving facility verification.");
            }
            documents.forEach(document -> {
                document.setVerified(true);
                document.setReviewStatus("VERIFIED");
                document.setReviewNotes(null);
                document.setReviewedAt(Instant.now());
                document.setReviewedBy(principal.getId());
                facilityDocumentRepository.save(document);
            });
        } else {
            documents.forEach(document -> {
                document.setVerified(false);
                document.setReviewStatus("REJECTED");
                document.setReviewNotes(notes);
                document.setReviewedAt(Instant.now());
                document.setReviewedBy(principal.getId());
                facilityDocumentRepository.save(document);
            });
        }
        facility.setKycStatus(approved ? "VERIFIED" : "REJECTED");
        facility.setVerifiedAt(approved ? Instant.now() : null);
        facility.setKycNotes(notes);
        FacilityProfile saved = facilityProfileRepository.save(facility);

        auditLogService.logEvent(principal.getId(), "ADMIN_FACILITY_KYC_REVIEWED", "FacilityProfile", saved.getId().toString(), null);

        return mapFacilityToDto(saved);
    }

    @Transactional(readOnly = true)
    public List<JobPostingDto> getPostings(String status) {
        List<JobPosting> list;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            list = jobPostingRepository.findAll();
        } else if ("PENDING".equalsIgnoreCase(status) || "PENDING_APPROVAL".equalsIgnoreCase(status)) {
            list = jobPostingRepository.findByStatus("PENDING_APPROVAL");
        } else if ("OPEN".equalsIgnoreCase(status) || "ACTIVE".equalsIgnoreCase(status) || "APPROVED".equalsIgnoreCase(status)) {
            list = jobPostingRepository.findByStatus("OPEN");
        } else {
            list = jobPostingRepository.findByStatus(status.trim().toUpperCase());
        }
        return list.stream()
                .filter(j -> j.getDeletedAt() == null)
                .map(j -> {
                    FacilityProfile f = facilityProfileRepository.findById(j.getFacilityId()).orElse(null);
                    return JobPostingDto.builder()
                            .id(j.getId())
                            .facilityId(j.getFacilityId())
                            .facilityName(f != null ? f.getHospitalName() : "Hospital")
                            .city(j.getCity())
                            .title(j.getTitle())
                            .department(j.getDepartment())
                            .employmentType(j.getEmploymentType())
                            .internship(j.isInternship())
                            .openings(j.getOpenings())
                            .salaryMinPaise(j.getSalaryMin() != null ? j.getSalaryMin().multiply(BigDecimal.valueOf(100)).longValue() : 0L)
                            .salaryMaxPaise(j.getSalaryMax() != null ? j.getSalaryMax().multiply(BigDecimal.valueOf(100)).longValue() : 0L)
                            .experienceRequired(j.getExperienceRequired())
                            .qualificationRequired(j.getQualificationRequired())
                            .description(j.getDescription())
                            .status(j.getStatus())
                            .postedAt(j.getCreatedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<JobPostingDto> getPendingPostings() {
        return getPostings(null);
    }

    @Transactional
    public void reviewPosting(CustomUserPrincipal principal, UUID postingId, AdminKycReviewRequest request) {
        JobPosting posting = jobPostingRepository.findById(postingId)
                .orElseThrow(() -> new ResourceNotFoundException("Job posting not found"));

        boolean approved = "APPROVE".equalsIgnoreCase(request.getAction());
        posting.setStatus(approved ? "OPEN" : "REJECTED");
        posting.setModeratedBy(principal.getId());
        posting.setModerationNotes(request.getNotes());
        jobPostingRepository.save(posting);

        // Notify Facility
        FacilityProfile facility = facilityProfileRepository.findById(posting.getFacilityId()).orElse(null);
        if (facility != null) {
            Notification notif = Notification.builder()
                    .userId(facility.getUserId())
                    .title("Job Requirement " + (approved ? "Approved & Live" : "Rejected"))
                    .message(approved ? "Your posting for " + posting.getTitle() + " has been approved by Admin and is now live on FALE." :
                            "Your posting for " + posting.getTitle() + " was rejected: " + (request.getNotes() != null ? request.getNotes() : "Guidelines not met."))
                    .type("POSTING")
                    .actionUrl("/employer")
                    .read(false)
                    .build();
            notificationRepository.save(notif);
        }

        // Notify matching candidates of new approved role (Smart AI Match)
        if (approved) {
            List<CandidateProfile> candidates = candidateProfileRepository.findAll();
            for (CandidateProfile c : candidates) {
                boolean matchesSpecialty = (c.getSpecialty() != null && posting.getDepartment() != null &&
                        c.getSpecialty().toLowerCase().contains(posting.getDepartment().toLowerCase()))
                        || (c.getProfession() != null && posting.getTitle().toLowerCase().contains(c.getProfession().toLowerCase()));
                if (matchesSpecialty) {
                    Notification matchNotif = Notification.builder()
                            .userId(c.getUserId())
                            .title("Smart AI Match: " + posting.getTitle())
                            .message((facility != null ? facility.getHospitalName() : "Partner Hospital") + " posted a new opening matching your clinical specialty in " + (posting.getCity() != null ? posting.getCity() : "your region") + ".")
                            .type("JOB_MATCH")
                            .actionUrl("/jobs")
                            .read(false)
                            .build();
                    notificationRepository.save(matchNotif);
                }
            }
        }

        auditLogService.logEvent(principal.getId(), "ADMIN_POSTING_REVIEWED", "JobPosting", postingId.toString(), null);
    }

    @Transactional(readOnly = true)
    public List<JobApplicationDto> getAdminApplications(String status) {
        List<JobApplication> apps = (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status))
                ? jobApplicationRepository.findByStatusOrderByAppliedAtDesc(status)
                : jobApplicationRepository.findAllByOrderByAppliedAtDesc();

        return apps.stream()
                .map(app -> {
                    JobPosting job = jobPostingRepository.findById(app.getJobId()).orElse(null);
                    CandidateProfile candidate = candidateProfileRepository.findById(app.getCandidateId()).orElse(null);
                    FacilityProfile facility = job != null ? facilityProfileRepository.findById(job.getFacilityId()).orElse(null) : null;
                    User candidateUser = candidate != null ? userRepository.findById(candidate.getUserId()).orElse(null) : null;
                    List<CandidateDocumentDto> docs = candidate != null
                            ? candidateDocumentRepository.findByCandidateId(candidate.getId()).stream()
                                    .map(d -> CandidateDocumentDto.builder()
                                            .id(d.getId())
                                            .documentType(d.getDocumentType())
                                            .originalFileName(d.getOriginalFileName())
                                            .fileUrl(d.getFileUrl())
                                            .fileSizeBytes(d.getFileSizeBytes())
                                            .mimeType(d.getMimeType())
                                            .verified(d.isVerified())
                                            .reviewStatus(d.getReviewStatus())
                                            .reviewNotes(d.getReviewNotes())
                                            .reviewedAt(d.getReviewedAt())
                                            .createdAt(d.getCreatedAt())
                                            .build())
                                    .collect(Collectors.toList())
                            : Collections.emptyList();

                    boolean candIsStudent = candidateUser != null && "STUDENT".equalsIgnoreCase(candidateUser.getCandidateLevel());
                    int canonicalScore = (candidate != null && job != null)
                            ? ClinicalMatchingEngine.calculateJobMatch(candidate, candIsStudent, job)
                            : 0;

                    return JobApplicationDto.builder()
                            .id(app.getId())
                            .jobId(app.getJobId())
                            .jobTitle(job != null ? job.getTitle() : "Healthcare Role")
                            .candidateId(app.getCandidateId())
                            .candidateName(candidate != null ? candidate.getName() : "Candidate")
                            .candidateRole(candidate != null ? (candidate.getProfession() != null ? candidate.getProfession() : candidate.getCourse()) : null)
                            .candidateSpecialty(candidate != null ? candidate.getSpecialty() : null)
                            .candidateCity(candidate != null ? candidate.getCity() : null)
                            .candidateState(candidate != null ? candidate.getState() : null)
                            .candidateQualification(candidate != null ? candidate.getQualification() : null)
                            .candidateCouncil(candidate != null ? (candidate.getCouncil() != null ? candidate.getCouncil() : candidate.getCouncilState()) : null)
                            .candidateBio(candidate != null ? candidate.getBio() : null)
                            .candidateNoticePeriod(candidate != null ? candidate.getNoticePeriod() : null)
                            .expectedSalaryMinPaise(candidate != null ? candidate.getExpectedSalaryMinPaise() : null)
                            .expectedSalaryMaxPaise(candidate != null ? candidate.getExpectedSalaryMaxPaise() : null)
                            .candidateExperience(candidate != null ? candidate.getExperienceYears() : null)
                            .candidatePhone(candidateUser != null ? candidateUser.getPhone() : null)
                            .candidateEmail(candidateUser != null ? candidateUser.getEmail() : null)
                            .candidateDocuments(docs)
                            .councilVerified(candidate != null && "VERIFIED".equalsIgnoreCase(candidate.getKycStatus()))
                            .regNumber(candidate != null ? candidate.getRegNumber() : null)
                            .facilityName(facility != null ? facility.getHospitalName() : "Hospital Partner")
                            .department(job != null ? job.getDepartment() : "Clinical")
                            .city(job != null ? job.getCity() : "Location")
                            .status(app.getStatus())
                            .firstHireFeeWaived(app.isFirstHireFeeWaived())
                            .matchScore(canonicalScore)
                            .appliedAt(app.getAppliedAt())
                            .interviewScheduledAt(app.getInterviewScheduledAt())
                            .interviewLocationOrLink(app.getInterviewLocationOrLink())
                            .withdrawalReason(app.getWithdrawalReason())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void screenApplication(CustomUserPrincipal principal, UUID applicationId, AdminApplicationScreeningRequest request) {
        JobApplication application = jobApplicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found"));

        boolean shortlist = "SHORTLIST".equalsIgnoreCase(request.getAction());
        application.setStatus(shortlist ? "SHORTLISTED" : "REJECTED");
        if (!shortlist && request.getNotes() != null) {
            application.setWithdrawalReason("Admin Screening: " + request.getNotes());
        }
        JobApplication saved = jobApplicationRepository.save(application);

        JobPosting job = jobPostingRepository.findById(application.getJobId()).orElse(null);
        CandidateProfile candidate = candidateProfileRepository.findById(application.getCandidateId()).orElse(null);

        // Notify Candidate
        if (candidate != null) {
            Notification candidateNotif = Notification.builder()
                    .userId(candidate.getUserId())
                    .title("Application " + (shortlist ? "Shortlisted!" : "Update"))
                    .message(shortlist
                            ? "Congratulations! Your application for " + (job != null ? job.getTitle() : "position") + " has been shortlisted by FALE Admin and forwarded to the hospital."
                            : "Your application for " + (job != null ? job.getTitle() : "position") + " was not shortlisted: " + (request.getNotes() != null ? request.getNotes() : "Guidelines not met."))
                    .type("APPLICATION")
                    .actionUrl("/applications")
                    .read(false)
                    .build();
            notificationRepository.save(candidateNotif);
        }

        // Notify Facility if shortlisted
        if (shortlist && job != null) {
            FacilityProfile facility = facilityProfileRepository.findById(job.getFacilityId()).orElse(null);
            if (facility != null) {
                Notification facilityNotif = Notification.builder()
                        .userId(facility.getUserId())
                        .title("New Shortlisted Applicant")
                        .message("FALE Admin shortlisted a verified candidate for " + job.getTitle() + " (Match: " + saved.getMatchScore() + "%).")
                        .type("APPLICATION")
                        .actionUrl("/employer/applicants")
                        .read(false)
                        .build();
                notificationRepository.save(facilityNotif);
            }
        }

        auditLogService.logEvent(principal.getId(), "ADMIN_APPLICATION_SCREENED", "JobApplication", saved.getId().toString(), null);
    }

    @Transactional(readOnly = true)
    public List<ShiftClaimDto> getPendingPayouts() {
        return shiftClaimRepository.findByPayoutStatus("PENDING_DISBURSEMENT").stream()
                .map(c -> {
                    LocumShift s = locumShiftRepository.findById(c.getShiftId()).orElse(null);
                    FacilityProfile f = s != null ? facilityProfileRepository.findById(s.getFacilityId()).orElse(null) : null;
                    return ShiftClaimDto.builder()
                            .id(c.getId())
                            .shiftId(c.getShiftId())
                            .shiftTitle(s != null ? s.getTitle() : "Locum Duty")
                            .facilityName(f != null ? f.getHospitalName() : "Hospital")
                            .department(s != null ? s.getDepartment() : "Department")
                            .hours(s != null ? s.getHours() : 8)
                            .status(c.getStatus())
                            .grossAmountPaise(c.getGrossAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .platformFeePaise(c.getPlatformFee().multiply(BigDecimal.valueOf(100)).longValue())
                            .tdsAmountPaise(c.getTdsAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .netAmountPaise(c.getNetAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .payoutStatus(c.getPayoutStatus())
                            .payoutSlipRef(c.getPayoutSlipRef())
                            .completedAt(c.getCompletedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void disbursePayout(CustomUserPrincipal principal, UUID claimId, AdminPayoutApprovalRequest request) {
        ShiftClaim claim = shiftClaimRepository.findByIdWithLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift claim not found"));

        if (!"COMPLETED".equalsIgnoreCase(claim.getStatus())) {
            throw new BadRequestException("Cannot disburse payout before timesheet is COMPLETED. Current status: " + claim.getStatus());
        }
        if (!"PENDING_DISBURSEMENT".equalsIgnoreCase(claim.getPayoutStatus())) {
            throw new BadRequestException("Claim is not pending disbursement. Current payout status: " + claim.getPayoutStatus());
        }

        LocumShift shift = locumShiftRepository.findById(claim.getShiftId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));

        CandidatePayoutMethod destination = candidatePayoutMethodRepository.findByCandidateIdWithLock(claim.getCandidateId())
                .filter(m -> "Verified".equalsIgnoreCase(m.getStatus()) && m.getVerifiedAt() != null).orElseThrow(() -> new BadRequestException("The candidate payout destination must have verified ownership before recording payment."));
        if (request.getUtr() == null || !request.getUtr().trim().matches("[A-Za-z0-9]{8,30}")) throw new BadRequestException("Enter the actual 8-30 character bank payment reference.");
        if (walletTransactionRepository.existsByUtr(request.getUtr().trim().toUpperCase())) throw new BadRequestException("This bank reference is already recorded.");
        claim.setPayoutMethodSnapshot(FinanceReviewService.maskDestination(destination));
        candidateProfileRepository.findById(claim.getCandidateId()).ifPresent(candidate -> {
            claim.setPayoutCandidateName(candidate.getName()); claim.setPayoutRegistrationNumber(candidate.getRegNumber());
        });
        if (claim.getPayoutSlipRef() == null || claim.getPayoutSlipRef().isBlank()) claim.setPayoutSlipRef(DocumentReferences.payout(claim.getId()));
        claim.setPayoutStatus("DISBURSED");
        claim.setUtr(request.getUtr().trim().toUpperCase());
        claim.setDisbursedAt(Instant.now());
        shiftClaimRepository.save(claim);

        // Settle worker gross + proportional facility fee from locked escrow -> totalDisbursed
        BigDecimal facFeePct = shift.getFacilityFeePercent() != null ? shift.getFacilityFeePercent() : BigDecimal.ZERO;
        BigDecimal slotFacFee = claim.getGrossAmount().multiply(facFeePct)
                .divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
        if (claim.getHospitalFeeAmount() != null) slotFacFee = claim.getHospitalFeeAmount();
        BigDecimal slotGst = claim.getHospitalFeeGstAmount() != null ? claim.getHospitalFeeGstAmount() : ShiftCharges.gst(slotFacFee, shift);
        BigDecimal totalEscrowSettle = claim.getGrossAmount().add(slotFacFee).add(slotGst);

        FacilityWallet wallet = facilityWalletRepository.findByFacilityIdWithLock(shift.getFacilityId())
                .orElseThrow(() -> new ResourceNotFoundException("Facility wallet not found"));

        if (wallet.getLockedEscrowBalance().compareTo(totalEscrowSettle) < 0) throw new BadRequestException("Escrow reserve is insufficient for this payout.");
        BigDecimal safeSub = totalEscrowSettle;
        wallet.setLockedEscrowBalance(wallet.getLockedEscrowBalance().subtract(safeSub));
        wallet.setTotalDisbursed(wallet.getTotalDisbursed().add(totalEscrowSettle));
        facilityWalletRepository.save(wallet);

        SettlementRecords.save(walletTransactionRepository, wallet, claim, shift, totalEscrowSettle, slotFacFee, slotGst, true);
        auditLogService.logEvent(principal.getId(), "PAYOUT_BANK_REFERENCE_RECORDED", "ShiftClaim", claim.getId().toString(), request.getNotes() == null ? Map.of() : Map.of("notes",request.getNotes()));

        // Notify Clinician
        CandidateProfile candidate = candidateProfileRepository.findById(claim.getCandidateId()).orElse(null);
        if (candidate != null) {
            Notification notif = Notification.builder()
                    .userId(candidate.getUserId())
                    .title("Escrow Payout Disbursed")
                    .message("₹" + claim.getNetAmount() + " has been disbursed to your verified payout method. Banking UTR: " + request.getUtr())
                    .type("PAYOUT")
                    .actionUrl("/earnings")
                    .read(false)
                    .build();
            notificationRepository.save(notif);
        }

        auditLogService.logEvent(principal.getId(), "ADMIN_SHIFT_PAYOUT_DISBURSED", "ShiftClaim", claimId.toString(), null);
    }

    @Transactional(readOnly = true)
    public List<HuddlePostDto> getFlaggedPosts() {
        return huddlePostRepository.findFlaggedPosts().stream()
                .map(huddleService::mapPostToDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<HuddlePostDto> getReviewCases() {
        return huddlePostRepository.findReviewPosts().stream()
                .map(huddleService::mapPostToDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public HuddlePostDto approveReviewCase(CustomUserPrincipal principal, UUID postId) {
        HuddlePost post = huddlePostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Huddle post not found"));
        post.setStatus("LIVE");
        HuddlePost saved = huddlePostRepository.save(post);
        auditLogService.logEvent(principal.getId(), "ADMIN_HUDDLE_CASE_APPROVED", "HuddlePost", postId.toString(), null);
        return huddleService.mapPostToDto(saved);
    }

    @Transactional
    public void rejectReviewCase(CustomUserPrincipal principal, UUID postId) {
        HuddlePost post = huddlePostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Huddle post not found"));
        post.setStatus("REMOVED");
        post.setDeletedAt(Instant.now());
        huddlePostRepository.save(post);
        auditLogService.logEvent(principal.getId(), "ADMIN_HUDDLE_CASE_REJECTED", "HuddlePost", postId.toString(), null);
    }

    @Transactional
    public void resolvePostFlag(CustomUserPrincipal principal, UUID postId, boolean remove) {
        HuddlePost post = huddlePostRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException("Huddle post not found"));

        if (remove) {
            post.setStatus("REMOVED");
            post.setDeletedAt(Instant.now());
        } else {
            post.setStatus("LIVE");
            post.setFlagCount(0);
        }
        huddlePostRepository.save(post);

        huddleFlagRepository.findByResolvedFalseOrderByCreatedAtDesc().stream()
                .filter(f -> f.getPostId().equals(postId))
                .forEach(f -> {
                    f.setResolved(true);
                    huddleFlagRepository.save(f);
                });

        auditLogService.logEvent(principal.getId(), "ADMIN_HUDDLE_FLAG_RESOLVED", "HuddlePost", postId.toString(), null);
    }

    @Transactional
    public HuddlePostDto togglePinHuddlePost(UUID postId) {
        return huddleService.togglePinPost(postId);
    }

    @Transactional(readOnly = true)
    public List<MentorApplicationDto> getMentorApplications() {
        return mentorApplicationRepository.findAllByOrderByAppliedAtDesc().stream()
                .map(m -> MentorApplicationDto.builder()
                        .id(m.getId())
                        .candidateId(m.getCandidateId())
                        .userId(m.getUserId())
                        .name(m.getName())
                        .profession(m.getProfession())
                        .specialty(m.getSpecialty())
                        .yearsExperience(m.getYearsExperience())
                        .organization(m.getOrganization())
                        .status(m.getStatus())
                        .verified("APPROVED".equalsIgnoreCase(m.getStatus()))
                        .appliedAt(m.getAppliedAt())
                        .reviewedAt(m.getReviewedAt())
                        .adminNotes(m.getAdminNotes())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public MentorApplicationDto reviewMentorApplication(CustomUserPrincipal principal, UUID applicationId, boolean approve, String notes) {
        MentorApplication app = mentorApplicationRepository.findById(applicationId)
                .orElseGet(() -> mentorApplicationRepository.findByCandidateId(applicationId)
                        .orElseThrow(() -> new ResourceNotFoundException("Mentor application not found with id: " + applicationId)));

        app.setStatus(approve ? "APPROVED" : "REJECTED");
        app.setReviewedAt(Instant.now());
        app.setAdminNotes(notes);
        MentorApplication saved = mentorApplicationRepository.save(app);

        if (app.getCandidateId() != null) {
            candidateProfileRepository.findById(app.getCandidateId()).ifPresent(cp -> {
                cp.setIsMentor(approve);
                cp.setMentorStatus(approve ? "APPROVED" : "REJECTED");
                candidateProfileRepository.save(cp);
            });
        }

        auditLogService.logEvent(principal.getId(), approve ? "ADMIN_MENTOR_APPROVED" : "ADMIN_MENTOR_REJECTED", "MentorApplication", applicationId.toString(), null);

        return MentorApplicationDto.builder()
                .id(saved.getId())
                .candidateId(saved.getCandidateId())
                .userId(saved.getUserId())
                .name(saved.getName())
                .profession(saved.getProfession())
                .specialty(saved.getSpecialty())
                .yearsExperience(saved.getYearsExperience())
                .organization(saved.getOrganization())
                .status(saved.getStatus())
                .verified(approve)
                .appliedAt(saved.getAppliedAt())
                .reviewedAt(saved.getReviewedAt())
                .adminNotes(saved.getAdminNotes())
                .build();
    }

    @Transactional
    public MentorApplicationDto toggleMentorSeal(CustomUserPrincipal principal, UUID id) {
        MentorApplication app = mentorApplicationRepository.findById(id)
                .orElseGet(() -> mentorApplicationRepository.findByCandidateId(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Mentor not found with id: " + id)));

        boolean willApprove = !"APPROVED".equalsIgnoreCase(app.getStatus());
        app.setStatus(willApprove ? "APPROVED" : "REJECTED");
        app.setReviewedAt(Instant.now());
        MentorApplication saved = mentorApplicationRepository.save(app);

        if (app.getCandidateId() != null) {
            candidateProfileRepository.findById(app.getCandidateId()).ifPresent(cp -> {
                cp.setIsMentor(willApprove);
                cp.setMentorStatus(willApprove ? "APPROVED" : "REJECTED");
                candidateProfileRepository.save(cp);
            });
        }

        auditLogService.logEvent(principal.getId(), willApprove ? "ADMIN_MENTOR_TOGGLED_ACTIVE" : "ADMIN_MENTOR_TOGGLED_SUSPENDED", "MentorApplication", id.toString(), null);

        return MentorApplicationDto.builder()
                .id(saved.getId())
                .candidateId(saved.getCandidateId())
                .userId(saved.getUserId())
                .name(saved.getName())
                .profession(saved.getProfession())
                .specialty(saved.getSpecialty())
                .yearsExperience(saved.getYearsExperience())
                .organization(saved.getOrganization())
                .status(saved.getStatus())
                .verified(willApprove)
                .appliedAt(saved.getAppliedAt())
                .reviewedAt(saved.getReviewedAt())
                .adminNotes(saved.getAdminNotes())
                .build();
    }

    @Transactional
    public MentorApplicationDto onboardMentor(CustomUserPrincipal principal, MentorApplicationDto request) {
        MentorApplication app = MentorApplication.builder()
                .name(request.getName() != null ? request.getName().trim() : "Clinical Mentor")
                .profession(request.getProfession())
                .specialty(request.getSpecialty())
                .yearsExperience(request.getYearsExperience() > 0 ? request.getYearsExperience() : 3)
                .organization(request.getOrganization())
                .status("APPROVED")
                .appliedAt(Instant.now())
                .reviewedAt(Instant.now())
                .adminNotes("Directly onboarded and certified by Administrator")
                .build();

        MentorApplication saved = mentorApplicationRepository.save(app);
        auditLogService.logEvent(principal.getId(), "ADMIN_MENTOR_ONBOARDED", "MentorApplication", saved.getId().toString(), null);

        return MentorApplicationDto.builder()
                .id(saved.getId())
                .name(saved.getName())
                .profession(saved.getProfession())
                .specialty(saved.getSpecialty())
                .yearsExperience(saved.getYearsExperience())
                .organization(saved.getOrganization())
                .status(saved.getStatus())
                .verified(true)
                .appliedAt(saved.getAppliedAt())
                .reviewedAt(saved.getReviewedAt())
                .adminNotes(saved.getAdminNotes())
                .build();
    }

    @Transactional(readOnly = true)
    public List<AuditEvent> getAuditLogs() {
        return auditEventRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<LocumShiftDto> getShifts(String status) {
        List<LocumShift> list;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            list = locumShiftRepository.findAll();
        } else if ("PENDING".equalsIgnoreCase(status) || "PENDING_APPROVAL".equalsIgnoreCase(status)) {
            list = locumShiftRepository.findByStatus("PENDING_APPROVAL");
        } else if ("OPEN".equalsIgnoreCase(status) || "ACTIVE".equalsIgnoreCase(status) || "APPROVED".equalsIgnoreCase(status) || "LIVE".equalsIgnoreCase(status) || "PUBLISHED".equalsIgnoreCase(status)) {
            list = locumShiftRepository.findByStatus("OPEN");
        } else {
            list = locumShiftRepository.findByStatus(status.trim().toUpperCase());
        }

        return list.stream()
                .map(s -> {
                    FacilityProfile facility = facilityProfileRepository.findById(s.getFacilityId()).orElse(null);
                    BigDecimal totalPay = s.getRatePerHour().add(s.getSurgeRatePerHour()).multiply(BigDecimal.valueOf(s.getHours()));
                    return LocumShiftDto.builder()
                            .id(s.getId())
                            .facilityId(s.getFacilityId())
                            .facilityName(facility != null ? facility.getHospitalName() : "Partner Facility")
                            .city(facility != null && facility.getCity() != null ? facility.getCity() : "Pan-India")
                            .title(s.getTitle())
                            .details(s.getDetails())
                            .department(s.getDepartment())
                            .description(s.getDescription())
                            .startAt(s.getStartAt())
                            .endAt(s.getEndAt())
                            .hours(s.getHours())
                            .ratePerHourPaise(s.getRatePerHour().multiply(BigDecimal.valueOf(100)).longValue())
                            .surgeRatePerHourPaise(s.getSurgeRatePerHour().multiply(BigDecimal.valueOf(100)).longValue())
                            .surgeLabel(s.getSurgeLabel())
                            .totalPayPaise(totalPay.multiply(BigDecimal.valueOf(100)).longValue())
                            .facilityFeePercent(s.getFacilityFeePercent() != null ? s.getFacilityFeePercent().doubleValue() : 0.0)
                            .facilityFeePaise(s.getFacilityFeeAmount() != null ? s.getFacilityFeeAmount().multiply(BigDecimal.valueOf(100)).longValue() : 0L)
                            .platformFeeGstPercent(ShiftCharges.zero(s.getPlatformFeeGstPercent()).doubleValue())
                            .platformFeeGstPaise(ShiftCharges.reservedGst(s).movePointRight(2).longValueExact())
                            .totalEscrowRequiredPaise(totalPay.multiply(BigDecimal.valueOf(s.getOpenings())).add(ShiftCharges.zero(s.getFacilityFeeAmount())).add(ShiftCharges.reservedGst(s)).movePointRight(2).longValueExact())
                            .autoApproved(s.isAutoApproved())
                            .openings(s.getOpenings())
                            .slotsClaimed(s.getSlotsClaimed())
                            .urgent(s.isUrgent())
                            .status(s.getStatus())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<LocumShiftDto> getPendingShifts() {
        return getShifts("PENDING_APPROVAL");
    }

    @Transactional
    public void reviewShift(CustomUserPrincipal principal, UUID shiftId, AdminKycReviewRequest request) {
        LocumShift shift = locumShiftRepository.findByIdWithLock(shiftId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));

        if (!"PENDING_APPROVAL".equalsIgnoreCase(shift.getStatus())) {
            throw new BadRequestException("Only PENDING_APPROVAL shifts can be approved or rejected. Current status: " + shift.getStatus());
        }

        boolean approve = "APPROVE".equalsIgnoreCase(request.getAction());
        if (approve) {
            shift.setStatus("OPEN");
            facilityProfileRepository.findById(shift.getFacilityId()).ifPresent(facility -> {
                facility.setFirstShiftApproved(true); facilityProfileRepository.save(facility);
            });
            locumShiftRepository.save(shift);
            shiftManagementService.beginBenchPriorityWindow(shift);

            FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);
            if (facility != null) {
                notificationRepository.save(Notification.builder()
                        .userId(facility.getUserId())
                        .title("Locum Shift Approved & Live")
                        .message("Your first locum shift \"" + shift.getTitle() + "\" has been approved by Compliance Admin and is now live. Future shifts will auto-publish immediately!")
                        .type("SHIFT")
                        .actionUrl("/employer/postings")
                        .read(false)
                        .build());

                shiftManagementService.notifyUrgentLocalClinicians(shift, facility);
            }

            auditLogService.logEvent(principal.getId(), "ADMIN_SHIFT_APPROVED", "LocumShift", shiftId.toString(), null);
        } else {
            shift.setStatus("REJECTED");
            locumShiftRepository.save(shift);

            FacilityWallet wallet = facilityWalletRepository.findByFacilityIdWithLock(shift.getFacilityId()).orElse(null);
            if (wallet != null) {
                BigDecimal effectiveHourlyRate = shift.getRatePerHour().add(shift.getSurgeRatePerHour());
                BigDecimal workerEscrow = effectiveHourlyRate.multiply(BigDecimal.valueOf(shift.getHours()))
                        .multiply(BigDecimal.valueOf(shift.getOpenings()));
                BigDecimal totalEscrow = workerEscrow.add(ShiftCharges.zero(shift.getFacilityFeeAmount())).add(ShiftCharges.reservedGst(shift));

                ShiftCharges.requireReserve(wallet, totalEscrow);
                BigDecimal safeSub = totalEscrow;
                wallet.setLockedEscrowBalance(wallet.getLockedEscrowBalance().subtract(safeSub));
                wallet.setAvailableBalance(wallet.getAvailableBalance().add(totalEscrow));
                facilityWalletRepository.save(wallet);

                String refundRef = "REFUND-SHIFT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                WalletTransaction tx = WalletTransaction.builder()
                        .walletId(wallet.getId())
                        .type("refund")
                        .amount(totalEscrow)
                        .platformFeeAmount(ShiftCharges.zero(shift.getFacilityFeeAmount())).platformFeeGstAmount(ShiftCharges.reservedGst(shift))
                        .balanceAfter(wallet.getAvailableBalance())
                        .status("Completed")
                        .refNumber(refundRef)
                        .title("Escrow Refund: " + shift.getTitle())
                        .subtitle("Shift rejected by admin: " + (request.getNotes() != null ? request.getNotes() : "Guidelines mismatch"))
                        .build();
                walletTransactionRepository.save(tx);
            }

            FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);
            if (facility != null) {
                notificationRepository.save(Notification.builder()
                        .userId(facility.getUserId())
                        .title("Locum Shift Rejected")
                        .message("Your locum shift \"" + shift.getTitle() + "\" was rejected: " + (request.getNotes() != null ? request.getNotes() : "Compliance mismatch") + ". Full escrow refunded.")
                        .type("SHIFT")
                        .actionUrl("/employer/wallet")
                        .read(false)
                        .build());
            }
            auditLogService.logEvent(principal.getId(), "ADMIN_SHIFT_REJECTED", "LocumShift", shiftId.toString(), null);
        }
    }

    @Transactional(readOnly = true)
    public List<ShiftClaimDto> getPendingShiftClaims() {
        return shiftClaimRepository.findByStatus("CLAIM_PENDING_ADMIN").stream()
                .map(c -> {
                    LocumShift shift = locumShiftRepository.findById(c.getShiftId()).orElse(null);
                    FacilityProfile facility = shift != null ? facilityProfileRepository.findById(shift.getFacilityId()).orElse(null) : null;
                    CandidateProfile candidate = candidateProfileRepository.findById(c.getCandidateId()).orElse(null);
                    User candUser = (candidate != null && candidate.getUserId() != null)
                            ? userRepository.findById(candidate.getUserId()).orElse(null)
                            : null;
                    boolean candIsStudent = candUser != null && "STUDENT".equalsIgnoreCase(candUser.getCandidateLevel());
                    int shiftMatch = (candidate != null && shift != null)
                            ? ClinicalMatchingEngine.calculateShiftMatch(candidate, candIsStudent, shift, facility)
                            : 0;

                    return ShiftClaimDto.builder()
                            .id(c.getId())
                            .shiftId(c.getShiftId())
                            .candidateId(c.getCandidateId())
                            .candidateName(candidate != null ? candidate.getName() : "Candidate")
                            .candidateRole(candidate != null ? candidate.getProfession() : "Clinical Practitioner")
                            .candidateSpecialty(candidate != null ? candidate.getSpecialty() : null)
                            .candidateCity(candidate != null ? candidate.getCity() : null)
                            .candidateQualification(candidate != null ? candidate.getQualification() : null)
                            .candidateExperience(candidate != null ? candidate.getExperienceYears() : null)
                            .councilVerified(candidate != null && "VERIFIED".equalsIgnoreCase(candidate.getKycStatus()))
                            .facilityName(facility != null ? facility.getHospitalName() : "Partner Facility")
                            .facilityCity(facility != null ? facility.getCity() : null)
                            .shiftTitle(shift != null ? shift.getTitle() : "Locum Shift")
                            .department(shift != null ? shift.getDepartment() : "General")
                            .hours(shift != null ? shift.getHours() : 8)
                            .startAt(shift != null ? shift.getStartAt() : null)
                            .endAt(shift != null ? shift.getEndAt() : null)
                            .grossAmountPaise(c.getGrossAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .platformFeePaise(c.getPlatformFee().multiply(BigDecimal.valueOf(100)).longValue())
                            .tdsAmountPaise(c.getTdsAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .netAmountPaise(c.getNetAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .status(c.getStatus())
                            .payoutStatus(c.getPayoutStatus())
                            .claimedAt(c.getClaimedAt())
                            .matchScore(shiftMatch)
                            .rejectionReason(null)
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ShiftClaimDto> getDisputedShiftClaims() {
        return shiftClaimRepository.findByStatusOrderByClaimedAtDesc("DISPUTED").stream()
                .map(c -> {
                    LocumShift shift = locumShiftRepository.findById(c.getShiftId()).orElse(null);
                    FacilityProfile facility = shift != null ? facilityProfileRepository.findById(shift.getFacilityId()).orElse(null) : null;
                    CandidateProfile candidate = candidateProfileRepository.findById(c.getCandidateId()).orElse(null);
                    return ShiftClaimDto.builder()
                            .id(c.getId())
                            .shiftId(c.getShiftId())
                            .candidateId(c.getCandidateId())
                            .candidateName(candidate != null ? candidate.getName() : "Candidate")
                            .candidateRole(candidate != null ? candidate.getProfession() : "Clinical Practitioner")
                            .facilityName(facility != null ? facility.getHospitalName() : "Partner Facility")
                            .facilityCity(facility != null ? facility.getCity() : null)
                            .shiftTitle(shift != null ? shift.getTitle() : "Locum Shift")
                            .department(shift != null ? shift.getDepartment() : "General")
                            .hours(shift != null ? shift.getHours() : 8)
                            .actualHours(c.getActualHours())
                            .startAt(shift != null ? shift.getStartAt() : null)
                            .endAt(shift != null ? shift.getEndAt() : null)
                            .grossAmountPaise(c.getGrossAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .platformFeePaise(c.getPlatformFee().multiply(BigDecimal.valueOf(100)).longValue())
                            .tdsAmountPaise(c.getTdsAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .netAmountPaise(c.getNetAmount().multiply(BigDecimal.valueOf(100)).longValue())
                            .status(c.getStatus())
                            .payoutStatus(c.getPayoutStatus())
                            .disputeReason(c.getDisputeReason())
                            .disputedAt(c.getDisputedAt())
                            .claimedAt(c.getClaimedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void resolveShiftDispute(CustomUserPrincipal principal, UUID claimId, ResolveDisputeRequest request) {
        ShiftClaim claim = shiftClaimRepository.findByIdWithLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift claim not found"));

        if (!"DISPUTED".equalsIgnoreCase(claim.getStatus())) {
            throw new BadRequestException("Shift claim is not in DISPUTED state. Current status: " + claim.getStatus());
        }
        if ("DISBURSED".equalsIgnoreCase(claim.getPayoutStatus())) {
            throw new BadRequestException("This payout has already been disbursed. A bank reversal must be reconciled before refunding it.");
        }

        LocumShift shift = locumShiftRepository.findByIdWithLock(claim.getShiftId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));
        FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);
        CandidateProfile candidate = candidateProfileRepository.findById(claim.getCandidateId()).orElse(null);

        String resolution = request.getResolution().trim().toUpperCase();
        String adminNotes = request.getNotes() != null && !request.getNotes().isBlank()
                ? request.getNotes().trim()
                : "Resolved by Compliance Admin";

        BigDecimal effectiveRate = shift.getRatePerHour().add(shift.getSurgeRatePerHour() != null ? shift.getSurgeRatePerHour() : BigDecimal.ZERO);
        int scheduledHours = shift.getHours() > 0 ? shift.getHours() : 8;
        BigDecimal facFeePct = shift.getFacilityFeePercent() != null ? shift.getFacilityFeePercent() : BigDecimal.ZERO;
        BigDecimal scheduledGross = effectiveRate.multiply(BigDecimal.valueOf(scheduledHours));
        BigDecimal scheduledFacFee = claim.getHospitalFeeAmount() != null ? claim.getHospitalFeeAmount() : scheduledGross.multiply(facFeePct).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);

        BigDecimal scheduledGst = claim.getHospitalFeeGstAmount() != null ? claim.getHospitalFeeGstAmount() : ShiftCharges.gst(scheduledFacFee, shift);
        BigDecimal reservedGross = claim.getCompletedAt() != null ? claim.getGrossAmount() : scheduledGross;

        if ("REFUND_HOSPITAL".equals(resolution)) {
            claim.setStatus("CANCELLED");
            claim.setCancelledAt(Instant.now());
            claim.setPayoutStatus("REFUNDED");
            claim.setDisputeReason((claim.getDisputeReason() != null ? claim.getDisputeReason() + " | " : "") + "Admin Resolution: " + adminNotes);
            shiftClaimRepository.save(claim);

            BigDecimal refundTotal = reservedGross.add(scheduledFacFee).add(scheduledGst);
            facilityWalletRepository.findByFacilityIdWithLock(shift.getFacilityId()).ifPresent(wallet -> {
                ShiftCharges.requireReserve(wallet, refundTotal);
                BigDecimal safeSub = refundTotal;
                wallet.setLockedEscrowBalance(wallet.getLockedEscrowBalance().subtract(safeSub));
                wallet.setAvailableBalance(wallet.getAvailableBalance().add(refundTotal));
                facilityWalletRepository.save(wallet);

                walletTransactionRepository.save(WalletTransaction.builder()
                        .walletId(wallet.getId())
                        .type("refund")
                        .amount(refundTotal)
                        .platformFeeAmount(scheduledFacFee).platformFeeGstAmount(scheduledGst)
                        .balanceAfter(wallet.getAvailableBalance())
                        .status("Refunded")
                        .invoiceId(DocumentReferences.next("CRN"))
                        .refNumber("DISP-REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                        .title("Dispute Refund: " + shift.getTitle())
                        .subtitle(adminNotes)
                        .build());
            });
            walletTransactionRepository.findByClaimIdAndType(claim.getId(), "disbursement").ifPresent(record -> {
                record.setStatus("Refunded");
                record.setPayoutLifecycleStatus("REVERSED");
                record.setPayoutUpdatedAt(Instant.now());
                record.setSubtitle("Settlement cancelled by dispute refund. See linked refund record.");
                walletTransactionRepository.save(record);
            });
            // Remove the refunded opening rather than publishing an unfunded replacement slot.
            shift.setFacilityFeeAmount(ShiftCharges.zero(shift.getFacilityFeeAmount()).subtract(scheduledFacFee).max(BigDecimal.ZERO));
            shift.setPlatformFeeGstAmount(ShiftCharges.reservedGst(shift).subtract(scheduledGst).max(BigDecimal.ZERO));
            shift.setSlotsClaimed(Math.max(0, shift.getSlotsClaimed() - 1));
            if (shift.getOpenings() <= 1) shift.setStatus("CANCELLED");
            else {
                shift.setOpenings(shift.getOpenings() - 1);
                shift.setStatus(shift.getSlotsClaimed() >= shift.getOpenings() ? "FILLED" : "OPEN");
            }
            locumShiftRepository.save(shift);
        } else {
            int approvedHrs = scheduledHours;
            if ("PARTIAL_SPLIT".equals(resolution)) {
                if (request.getApprovedHours() == null || request.getApprovedHours() < 1 || request.getApprovedHours() > scheduledHours) {
                    throw new BadRequestException("For PARTIAL_SPLIT, approvedHours must be between 1 and " + scheduledHours);
                }
                approvedHrs = request.getApprovedHours();
            } else if (!"RELEASE_TO_CANDIDATE".equals(resolution)) {
                throw new BadRequestException("Unsupported resolution: " + resolution + ". Use RELEASE_TO_CANDIDATE, PARTIAL_SPLIT, or REFUND_HOSPITAL.");
            }

            BigDecimal approvedGross = effectiveRate.multiply(BigDecimal.valueOf(approvedHrs));
            long priorCompleted = shiftClaimRepository.countCompletedClaimsExcluding(claim.getCandidateId(), claim.getId());
            BigDecimal candFeePct = BigDecimal.ZERO;
            BigDecimal tdsPct = getPlatformSettingDecimal("TDS_PERCENT", BigDecimal.valueOf(1.0));
            BigDecimal candFee = approvedGross.multiply(candFeePct).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            BigDecimal tds = approvedGross.multiply(tdsPct).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            BigDecimal net = approvedGross.subtract(candFee).subtract(tds);

            claim.setActualHours(approvedHrs);
            claim.setPlatformFeePercent(candFeePct);
            claim.setGrossAmount(approvedGross);
            claim.setPlatformFee(candFee);
            claim.setTdsAmount(tds);
            claim.setNetAmount(net);
            claim.setStatus("COMPLETED");
            claim.setCompletedAt(Instant.now());
            claim.setPayoutStatus("PENDING_DISBURSEMENT");
            claim.setDisputeReason((claim.getDisputeReason() != null ? claim.getDisputeReason() + " | " : "") + "Admin Resolution: " + adminNotes);
            shiftClaimRepository.save(claim);

            if (candidate != null) {
                candidate.setCompletedShiftsCount((candidate.getCompletedShiftsCount() != null ? candidate.getCompletedShiftsCount() : 0) + 1);
                candidateProfileRepository.save(candidate);
            }

            FacilityWallet settlement = facilityWalletRepository.findByFacilityIdWithLock(shift.getFacilityId())
                    .orElseThrow(() -> new ResourceNotFoundException("Hospital wallet not found"));
            ShiftCharges.requireReserve(settlement, reservedGross.add(scheduledFacFee).add(scheduledGst));
            if (settlement.getFirstCompletedShiftId() == null) settlement.setFirstCompletedShiftId(shift.getId());
            facilityWalletRepository.save(settlement);
            BigDecimal approvedFacFee = shift.getId().equals(settlement.getFirstCompletedShiftId()) ? BigDecimal.ZERO
                    : approvedGross.multiply(facFeePct).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP);
            claim.setHospitalFeeAmount(approvedFacFee);
            BigDecimal approvedGst = ShiftCharges.gst(approvedFacFee, shift);
            claim.setHospitalFeeGstAmount(approvedGst);
            shiftClaimRepository.save(claim);

            // Refund unused portion if partial split
            if (approvedGross.add(approvedFacFee).add(approvedGst).compareTo(reservedGross.add(scheduledFacFee).add(scheduledGst)) < 0) {
                BigDecimal refundDelta = reservedGross.add(scheduledFacFee).add(scheduledGst).subtract(approvedGross.add(approvedFacFee).add(approvedGst));
                if (refundDelta.compareTo(BigDecimal.ZERO) > 0) {
                    int finalApprovedHrs = approvedHrs;
                    facilityWalletRepository.findByFacilityIdWithLock(shift.getFacilityId()).ifPresent(wallet -> {
                        ShiftCharges.requireReserve(wallet, refundDelta);
                        BigDecimal safeSub = refundDelta;
                        wallet.setLockedEscrowBalance(wallet.getLockedEscrowBalance().subtract(safeSub));
                        wallet.setAvailableBalance(wallet.getAvailableBalance().add(refundDelta));
                        facilityWalletRepository.save(wallet);

                        walletTransactionRepository.save(WalletTransaction.builder()
                                .walletId(wallet.getId())
                                .type("refund")
                                .amount(refundDelta)
                                .platformFeeAmount(scheduledFacFee.subtract(approvedFacFee)).platformFeeGstAmount(scheduledGst.subtract(approvedGst))
                                .balanceAfter(wallet.getAvailableBalance())
                                .status("Refunded")
                                .invoiceId(DocumentReferences.next("CRN"))
                                .refNumber("DISP-SPLIT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                                .title("Partial Dispute Refund: " + shift.getTitle())
                                .subtitle("Mediated settlement (" + finalApprovedHrs + "h approved vs " + scheduledHours + "h scheduled)")
                                .build());
                    });
                }
            }

            BigDecimal extraReserve = approvedGross.add(approvedFacFee).add(approvedGst).subtract(reservedGross.add(scheduledFacFee).add(scheduledGst));
            if (extraReserve.signum() > 0) {
                if (settlement.getAvailableBalance().compareTo(extraReserve) < 0) throw new BadRequestException("Insufficient wallet balance for the approved settlement.");
                settlement.setAvailableBalance(settlement.getAvailableBalance().subtract(extraReserve));
                settlement.setLockedEscrowBalance(settlement.getLockedEscrowBalance().add(extraReserve));
                facilityWalletRepository.save(settlement);
                walletTransactionRepository.save(WalletTransaction.builder().walletId(settlement.getId()).type("escrow_hold")
                        .amount(extraReserve.negate()).platformFeeAmount(approvedFacFee.subtract(scheduledFacFee))
                        .platformFeeGstAmount(approvedGst.subtract(scheduledGst)).balanceAfter(settlement.getAvailableBalance())
                        .status("In Escrow").refNumber("DISP-HOLD-" + UUID.randomUUID().toString().substring(0, 8)).title("Dispute settlement reserve").build());
            }
            shift.setFacilityFeeAmount(ShiftCharges.zero(shift.getFacilityFeeAmount()).add(approvedFacFee).subtract(scheduledFacFee).max(BigDecimal.ZERO));
            shift.setPlatformFeeGstAmount(ShiftCharges.reservedGst(shift).add(approvedGst).subtract(scheduledGst).max(BigDecimal.ZERO));
            locumShiftRepository.save(shift);

            if (claim.getPayoutSlipRef() == null || claim.getPayoutSlipRef().isBlank()) claim.setPayoutSlipRef(DocumentReferences.payout(claim.getId()));
            SettlementRecords.save(walletTransactionRepository, settlement, claim, shift, approvedGross.add(approvedFacFee).add(approvedGst), approvedFacFee, approvedGst, false);

        }

        if (candidate != null) {
            notificationRepository.save(Notification.builder()
                    .userId(candidate.getUserId())
                    .title("Dispute Resolved: " + shift.getTitle())
                    .message("FALE Admin resolved your shift dispute (" + resolution + "): " + adminNotes)
                    .type("SHIFT")
                    .actionUrl("/shifts")
                    .read(false)
                    .build());
        }
        if (facility != null) {
            notificationRepository.save(Notification.builder()
                    .userId(facility.getUserId())
                    .title("Dispute Resolved: " + shift.getTitle())
                    .message("FALE Admin resolved shift dispute (" + resolution + "): " + adminNotes)
                    .type("SHIFT")
                    .actionUrl("/employer/wallet")
                    .read(false)
                    .build());
        }

        auditLogService.logEvent(principal.getId(), "ADMIN_SHIFT_DISPUTE_RESOLVED", "ShiftClaim", claimId.toString(), Map.of("resolution", resolution));
    }

    private BigDecimal getPlatformSettingDecimal(String key, BigDecimal fallback) {
        return platformSettingRepository.findById(key)
                .map(s -> {
                    try {
                        return new BigDecimal(s.getValue());
                    } catch (Exception e) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    @Transactional
    public void screenShiftClaim(CustomUserPrincipal principal, UUID claimId, AdminApplicationScreeningRequest request) {
        ShiftClaim claim = shiftClaimRepository.findByIdWithLock(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Shift claim not found"));

        LocumShift shift = locumShiftRepository.findByIdWithLock(claim.getShiftId())
                .orElseThrow(() -> new ResourceNotFoundException("Shift not found"));

        CandidateProfile candidate = candidateProfileRepository.findById(claim.getCandidateId()).orElse(null);
        FacilityProfile facility = facilityProfileRepository.findById(shift.getFacilityId()).orElse(null);

        if (!java.util.Set.of("CLAIMED", "CLAIM_PENDING_ADMIN").contains(claim.getStatus())) throw new BadRequestException("Only pending applications can be screened. Confirmed duties use the dispute workflow.");
        boolean confirm = "SHORTLIST".equalsIgnoreCase(request.getAction()) || "APPROVE".equalsIgnoreCase(request.getAction());
        if (confirm) {
            if (!java.util.Set.of("CLAIMED", "CLAIM_PENDING_ADMIN").contains(claim.getStatus())) throw new BadRequestException("Claim is already processed.");
            if (claim.getClaimExpiresAt() != null && !claim.getClaimExpiresAt().isAfter(java.time.Instant.now()))
                throw new BadRequestException("This shift request expired before review. Ask the candidate to claim an available shift again.");
            claim.setStatus("CLAIMED");
            shiftClaimRepository.save(claim);
        } else {
            claim.setStatus("REJECTED");
            claim.setPayoutStatus("REFUNDED");
            claim.setCheckInPin(null);
            shiftClaimRepository.save(claim);

            long reserved = shiftClaimRepository.findByShiftId(shift.getId()).stream().filter(ShiftRules::reservesSlot).count();
            shift.setSlotsClaimed((int) reserved);
            if (java.util.Set.of("OPEN", "FILLED").contains(shift.getStatus()) && reserved < shift.getOpenings()) shift.setStatus("OPEN");
            locumShiftRepository.save(shift);

            String reason = request.getNotes() != null ? request.getNotes() : "Ineligible for this shift";
            if (candidate != null) {
                notificationRepository.save(Notification.builder()
                        .userId(candidate.getUserId())
                        .title("Shift Claim Not Approved")
                        .message("Your claim for " + shift.getTitle() + " could not be approved: " + reason)
                        .type("SHIFT")
                        .actionUrl("/shifts")
                        .read(false)
                        .build());
            }
            auditLogService.logEvent(principal.getId(), "ADMIN_SHIFT_CLAIM_REJECTED", "ShiftClaim", claimId.toString(), null);
        }
    }

    private CandidateProfileDto mapCandidateToDto(CandidateProfile c) {
        User u = userRepository.findById(c.getUserId()).orElse(null);
        List<CandidateDocumentDto> docs = candidateDocumentRepository.findByCandidateId(c.getId()).stream()
                .map(d -> CandidateDocumentDto.builder()
                        .id(d.getId())
                        .documentType(d.getDocumentType())
                        .originalFileName(d.getOriginalFileName())
                        .fileUrl(d.getFileUrl())
                        .fileSizeBytes(d.getFileSizeBytes())
                        .mimeType(d.getMimeType())
                        .verified(d.isVerified())
                        .reviewStatus(d.getReviewStatus())
                        .reviewNotes(d.getReviewNotes())
                        .reviewedAt(d.getReviewedAt())
                        .createdAt(d.getCreatedAt())
                        .build())
                .collect(Collectors.toList());

        String kycStatus = c.getKycStatus();
        if (!"VERIFIED".equalsIgnoreCase(kycStatus) && !"REJECTED".equalsIgnoreCase(kycStatus)) {
            boolean student = u != null && "STUDENT".equalsIgnoreCase(u.getCandidateLevel());
            kycStatus = CandidateKycRequirements.hasRequiredDocuments(student,
                    candidateDocumentRepository.findByCandidateId(c.getId()), c.getUniversityRegNo())
                    ? "PENDING" : "DOCUMENTS_REQUIRED";
        }

        return CandidateProfileDto.builder()
                .id(c.getId())
                .userId(c.getUserId())
                .phone(u != null ? u.getPhone() : null)
                .email(u != null ? u.getEmail() : null)
                .name(c.getName())
                .gender(c.getGender())
                .dob(c.getDob())
                .city(c.getCity())
                .locality(c.getLocality())
                .state(c.getState())
                .pincode(c.getPincode())
                .addressLine(c.getAddressLine())
                .candidateLevel(u != null ? u.getCandidateLevel() : null)
                .isStudent(u != null && "STUDENT".equalsIgnoreCase(u.getCandidateLevel()))
                .course(c.getCourse())
                .college(c.getCollege())
                .studyYear(c.getStudyYear())
                .universityRegNo(c.getUniversityRegNo())
                .expectedGraduationYear(c.getExpectedGraduationYear())
                .profession(c.getProfession())
                .specialty(c.getSpecialty())
                .subSpecialties(jsonToList(c.getSubSpecialties()))
                .qualification(c.getQualification())
                .council(c.getCouncil())
                .councilState(c.getCouncilState())
                .regNumber(c.getRegNumber())
                .regYear(c.getRegYear())
                .experienceYears(c.getExperienceYears())
                .bio(c.getBio())
                .expectedSalaryMinPaise(c.getExpectedSalaryMinPaise())
                .expectedSalaryMaxPaise(c.getExpectedSalaryMaxPaise())
                .currentSalary(c.getCurrentSalary())
                .noticePeriod(c.getNoticePeriod())
                .employmentType(c.getEmploymentType())
                .availability(c.getAvailability())
                .skills(jsonToList(c.getSkills()))
                .languages(jsonToList(c.getLanguages()))
                .preferredCities(jsonToList(c.getPreferredCities()))
                .openToWork(c.getOpenToWork())
                .relocate(c.getRelocate())
                .kycStatus(kycStatus)
                .kycNotes(c.getKycNotes())
                .isMentor(Boolean.TRUE.equals(c.getIsMentor()))
                .mentorStatus(c.getMentorStatus() != null ? c.getMentorStatus() : "NONE")
                .verifiedAt(c.getVerifiedAt())
                .createdAt(c.getCreatedAt())
                .documents(docs)
                .build();
    }

    private List<String> jsonToList(String json) {
        if (json == null || json.isBlank()) return java.util.Collections.emptyList();
        String clean = json.trim();
        if (clean.startsWith("[") && clean.endsWith("]")) {
            clean = clean.substring(1, clean.length() - 1);
        }
        if (clean.isBlank()) return java.util.Collections.emptyList();
        return java.util.Arrays.stream(clean.split(","))
                .map(s -> s.replace("\"", "").trim())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }

    private FacilityProfileDto mapFacilityToDto(FacilityProfile f) {
        List<FacilityDocumentDto> docs = Collections.emptyList();
        if (f.getId() != null) {
            try {
                docs = facilityDocumentRepository.findByFacilityId(f.getId()).stream()
                        .map(d -> FacilityDocumentDto.builder()
                                .id(d.getId())
                                .documentType(d.getDocumentType())
                                .originalFileName(d.getOriginalFileName())
                                .fileUrl(d.getFileUrl())
                                .fileSizeBytes(d.getFileSizeBytes())
                                .mimeType(d.getMimeType())
                                .verified(d.isVerified())
                                .reviewStatus(d.getReviewStatus())
                                .reviewNotes(d.getReviewNotes())
                                .reviewedAt(d.getReviewedAt())
                                .createdAt(d.getCreatedAt())
                                .build())
                        .collect(Collectors.toList());
            } catch (Exception e) {
                log.warn("Failed to load facility docs for admin: {}", e.getMessage());
            }
        }

        return FacilityProfileDto.builder()
                .id(f.getId())
                .userId(f.getUserId())
                .hospitalName(f.getHospitalName())
                .facilityType(f.getFacilityType())
                .size(f.getSize())
                .about(f.getAbout())
                .website(f.getWebsite())
                .area(f.getArea())
                .city(f.getCity())
                .state(f.getState())
                .pincode(f.getPincode())
                .addressLine(f.getAddressLine())
                .beds(f.getBeds())
                .icuBeds(f.getIcuBeds())
                .licenseNumber(f.getLicenseNumber())
                .gst(f.getGst())
                .nabhNumber(f.getNabhNumber())
                .accreditationLevel(f.getAccreditationLevel())
                .contactPerson(f.getContactPerson())
                .designation(f.getDesignation())
                .contactPhone(f.getContactPhone())
                .contactEmail(f.getContactEmail())
                .departments(jsonToList(f.getDepartments()))
                .hiringNeeds(jsonToList(f.getHiringNeeds()))
                .facilityPhotos(jsonToList(f.getFacilityPhotos()))
                .logoUrl(f.getLogoUrl())
                .documents(docs)
                .kycStatus(f.getKycStatus())
                .kycNotes(f.getKycNotes())
                .verifiedAt(f.getVerifiedAt())
                .createdAt(f.getCreatedAt())
                .build();
    }
}
