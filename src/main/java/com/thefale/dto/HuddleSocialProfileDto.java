package com.thefale.dto;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class HuddleSocialProfileDto {
    private UUID userId;
    private String name;
    private String role;
    private String profession;
    private String specialty;
    private String level;
    private String location;
    private String headline;
    private String about;
    private boolean verified;
    private boolean mentor;
    private long postCount;
    private long followerCount;
    private long followingCount;
    private boolean followedByMe;
}
