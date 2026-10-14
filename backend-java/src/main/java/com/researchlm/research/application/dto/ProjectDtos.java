package com.researchlm.research.application.dto;

import com.researchlm.research.domain.Visibility;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {}

    public record CreateProjectCommand(
            String name,
            String description,
            Visibility visibility
    ) {}

    public record ProjectView(
            UUID id,
            UUID ownerId,
            String name,
            String description,
            Visibility visibility,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt
    ) {}
}
