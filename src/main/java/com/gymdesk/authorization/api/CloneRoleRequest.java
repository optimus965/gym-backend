package com.gymdesk.authorization.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Clone a protected default (or accessible role) into an org-scoped custom role. */
public record CloneRoleRequest(@NotBlank String sourceRoleId, @NotBlank @Size(max = 120) String name) {
}
