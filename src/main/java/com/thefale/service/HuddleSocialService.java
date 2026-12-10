package com.thefale.service;

import com.thefale.dto.HuddlePostDto;
import com.thefale.dto.HuddleSocialProfileDto;
import com.thefale.entity.*;
import com.thefale.exception.BadRequestException;
import com.thefale.exception.ForbiddenException;
import com.thefale.exception.ResourceNotFoundException;
import com.thefale.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HuddleSocialService {
    private final HuddleFollowRepository followRepository;
    private final UserRepository userRepository;
    private final CandidateProfileRepository candidateRepository;
    private final FacilityProfileRepository facilityRepository;
    private final HuddlePostRepository postRepository;
    private final MentorApplicationRepository mentorRepository;
    private final NotificationRepository notificationRepository;
    private final PhiProtectionService phiProtectionService;

    @Transactional(readOnly = true)
    public List<HuddleSocialProfileDto> following(UUID viewerId) {
        return followRepository.findByFollowerIdOrderByCreatedAtDesc(viewerId).stream()
                .map(f -> profile(f.getFollowedId(), viewerId)).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<HuddleSocialProfileDto> followers(UUID targetId, UUID viewerId) {
        requirePublicAccount(targetId);
        return followRepository.findByFollowedIdOrderByCreatedAtDesc(targetId).stream()
                .map(f -> profile(f.getFollowerId(), viewerId)).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<HuddleSocialProfileDto> profileFollowing(UUID targetId, UUID viewerId) {
        requirePublicAccount(targetId);
        return followRepository.findByFollowerIdOrderByCreatedAtDesc(targetId).stream()
                .map(f -> profile(f.getFollowedId(), viewerId)).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public HuddleSocialProfileDto profile(UUID targetId, UUID viewerId) {
        requirePublicAccount(targetId);
        return profileDto(targetId, viewerId);
    }

    @Transactional
    public HuddleSocialProfileDto follow(UUID followerId, UUID targetId) {
        if (followerId.equals(targetId)) throw new BadRequestException("You cannot follow your own profile.");
        requirePublicAccount(followerId);
        requirePublicAccount(targetId);
        if (!followRepository.existsByFollowerIdAndFollowedId(followerId, targetId)) {
            followRepository.save(HuddleFollow.builder().followerId(followerId).followedId(targetId).build());
            String followerName = accountName(followerId);
            notificationRepository.save(Notification.builder()
                    .userId(targetId)
                    .title("New Huddle follower")
                    .message(followerName + " started following your Huddle profile.")
                    .type("HUDDLE")
                    .actionUrl("/huddle?tab=followers")
                    .read(false)
                    .build());
        }
        return profileDto(targetId, followerId);
    }

    @Transactional
    public void unfollow(UUID followerId, UUID targetId) {
        followRepository.findByFollowerIdAndFollowedId(followerId, targetId)
                .ifPresent(followRepository::delete);
    }

    @Transactional
    public void removeFollower(UUID accountId, UUID followerId) {
        followRepository.findByFollowedIdAndFollowerId(accountId, followerId)
                .ifPresent(followRepository::delete);
    }

    @Transactional
    public void notifyFollowersOfPost(UUID authorId, HuddlePostDto post) {
        if (post == null || !"LIVE".equalsIgnoreCase(post.getStatus())) return;
        String author = accountName(authorId);
        String title = post.getTitle() == null || post.getTitle().isBlank() ? "a new Huddle post" : post.getTitle();
        for (HuddleFollow follow : followRepository.findByFollowedIdOrderByCreatedAtDesc(authorId)) {
            notificationRepository.save(Notification.builder()
                    .userId(follow.getFollowerId())
                    .title(author + " posted in Huddle")
                    .message(title)
                    .type("HUDDLE")
                    .actionUrl("/huddle?feed=following")
                    .read(false)
                    .build());
        }
    }

    @Transactional
    public HuddlePost repost(UUID userId, UUID postId, String note) {
        requireVerifiedPublisher(userId);
        if (note != null && note.length() > 500) throw new BadRequestException("Repost notes must be 500 characters or fewer.");
        if (note != null && !note.isBlank()) phiProtectionService.validateNoPhi(note);
        HuddlePost original = postRepository.findById(postId)
                .filter(p -> "LIVE".equalsIgnoreCase(p.getStatus()) && p.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("This Huddle post is no longer available to share."));
        if (Boolean.TRUE.equals(original.getIsAnonymous())) {
            throw new BadRequestException("Anonymous posts cannot be reposted.");
        }
        HuddlePost repost = HuddlePost.builder()
                .authorId(userId).title(original.getTitle()).body(original.getBody())
                .type(original.getType()).field(original.getField())
                .imageUrl(original.getImageUrl()).audioUrl(original.getAudioUrl())
                .audioDuration(original.getAudioDuration()).isAnonymous(false).status("LIVE")
                .upvotes(0).flagCount(0).repostOf(original.getId())
                .repostNote(note == null || note.isBlank() ? null : note.trim()).build();
        HuddlePost saved = postRepository.save(repost);
        HuddlePostDto shared = HuddlePostDto.builder().status("LIVE")
                .title("Shared a Huddle post: " + original.getTitle()).build();
        notifyFollowersOfPost(userId, shared);
        return saved;
    }

    private void requirePublicAccount(UUID id) {
        User user = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Huddle profile not found"));
        if ("ROLE_CANDIDATE".equalsIgnoreCase(user.getRole())) {
            if (!candidateRepository.existsByUserId(id)) throw new ResourceNotFoundException("Huddle profile not found");
        } else if ("ROLE_FACILITY".equalsIgnoreCase(user.getRole())) {
            if (!facilityRepository.existsByUserId(id)) throw new ResourceNotFoundException("Huddle profile not found");
        } else {
            throw new ResourceNotFoundException("Huddle profile not found");
        }
    }

    private void requireVerifiedPublisher(UUID id) {
        User user = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Huddle profile not found"));
        if ("ROLE_CANDIDATE".equalsIgnoreCase(user.getRole())) {
            CandidateProfile candidate = candidateRepository.findByUserId(id)
                    .orElseThrow(() -> new ForbiddenException("Complete candidate onboarding before reposting."));
            if (!"VERIFIED".equalsIgnoreCase(candidate.getKycStatus())) {
                throw new ForbiddenException("Candidate verification is required before reposting in Huddle.");
            }
            return;
        }
        if ("ROLE_FACILITY".equalsIgnoreCase(user.getRole())) {
            FacilityProfile facility = facilityRepository.findByUserId(id)
                    .orElseThrow(() -> new ForbiddenException("Complete hospital onboarding before reposting."));
            if (!"VERIFIED".equalsIgnoreCase(facility.getKycStatus())) {
                throw new ForbiddenException("Hospital verification is required before reposting in Huddle.");
            }
            return;
        }
        throw new ForbiddenException("Only verified healthcare members and hospitals can repost in Huddle.");
    }

    private HuddleSocialProfileDto profileDto(UUID id, UUID viewerId) {
        User user = userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Huddle profile not found"));
        long posts = postRepository.countByAuthorIdAndStatusAndDeletedAtIsNull(id, "LIVE");
        boolean followed = viewerId != null && followRepository.existsByFollowerIdAndFollowedId(viewerId, id);
        CandidateProfile candidate = candidateRepository.findByUserId(id).orElse(null);
        if (candidate != null) {
            boolean mentor = Boolean.TRUE.equals(candidate.getIsMentor()) || mentorRepository.findByCandidateId(candidate.getId())
                    .map(m -> "APPROVED".equalsIgnoreCase(m.getStatus())).orElse(false);
            String profession = first(candidate.getProfession(), candidate.getCourse(), "Healthcare professional");
            String specialty = candidate.getSpecialty();
            String location = join(candidate.getLocality(), candidate.getCity(), candidate.getState());
            String headline = join(profession, specialty, candidate.getQualification());
            return HuddleSocialProfileDto.builder().userId(id).name(candidate.getName()).role("candidate")
                    .profession(profession).specialty(specialty).level(user.getCandidateLevel())
                    .location(location).headline(headline).about(candidate.getBio())
                    .verified("VERIFIED".equalsIgnoreCase(candidate.getKycStatus())).mentor(mentor)
                    .postCount(posts).followerCount(followRepository.countByFollowedId(id))
                    .followingCount(followRepository.countByFollowerId(id)).followedByMe(followed).build();
        }
        FacilityProfile facility = facilityRepository.findByUserId(id)
                .orElseThrow(() -> new ResourceNotFoundException("Huddle profile not found"));
        String location = join(facility.getArea(), facility.getCity(), facility.getState());
        return HuddleSocialProfileDto.builder().userId(id).name(facility.getHospitalName()).role("hospital")
                .profession(facility.getFacilityType()).specialty(facility.getDepartments()).level("facility")
                .location(location).headline(join(facility.getFacilityType(), location)).about(facility.getAbout())
                .verified("VERIFIED".equalsIgnoreCase(facility.getKycStatus())).mentor(false)
                .postCount(posts).followerCount(followRepository.countByFollowedId(id))
                .followingCount(followRepository.countByFollowerId(id)).followedByMe(followed).build();
    }

    private String accountName(UUID id) {
        return candidateRepository.findByUserId(id).map(CandidateProfile::getName)
                .or(() -> facilityRepository.findByUserId(id).map(FacilityProfile::getHospitalName))
                .orElse("A Huddle member");
    }

    private static String first(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value.trim();
        return "";
    }

    private static String join(String... values) {
        return java.util.Arrays.stream(values).filter(v -> v != null && !v.isBlank()).map(String::trim)
                .distinct().collect(Collectors.joining(" · "));
    }
}
