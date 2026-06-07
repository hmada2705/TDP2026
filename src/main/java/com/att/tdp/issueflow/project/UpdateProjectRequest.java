package com.att.tdp.issueflow.project;

import jakarta.validation.constraints.Size;

public record UpdateProjectRequest(
        @Size(max = 128) String name,
        String description
) {
}
