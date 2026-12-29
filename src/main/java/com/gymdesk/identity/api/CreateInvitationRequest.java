package com.gymdesk.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Invites a person to join an organization as staff. A null/blank {@code branchId} requests an
 * organization-wide grant; a value scopes it to that branch (which must belong to the org).
 * A malformed email fails bean validation (422 with {@code fieldErrors}).
 */
public record CreateInvitationRequest(
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Size(max = 128) String roleId,
        @Size(max = 128) String branchId) {
}
