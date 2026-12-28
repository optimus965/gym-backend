package com.gymdesk.organizations.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload to add a branch to an existing organization. */
public record CreateBranchRequest(
        @NotBlank @Size(max = 200) String name,
        @Size(max = 120) String city) {
}
