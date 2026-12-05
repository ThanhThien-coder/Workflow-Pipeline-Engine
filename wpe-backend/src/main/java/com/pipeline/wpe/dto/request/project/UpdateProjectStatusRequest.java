package com.pipeline.wpe.dto.request.project;

import jakarta.validation.constraints.NotBlank;

public record UpdateProjectStatusRequest(
    @NotBlank(message = "Status is required.")
    String status
) {}
