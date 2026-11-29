package com.deepconnect.ats.candidate.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CandidateJobDescriptionRes(String title, String description, String employmentType,
        String workArrangement, List<Integer> workLocation, LocalDateTime publishedAt,
        String companyName, String companyLogoUrl) {
}
