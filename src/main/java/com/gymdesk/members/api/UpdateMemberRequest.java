package com.gymdesk.members.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Update-member payload. The client PUTs a full Member; unknown fields (id,
 * organizationId, linkedUserId, createdAtUtc) are ignored — identity, ownership
 * and tenancy are never reassigned through this endpoint.
 */
public record UpdateMemberRequest(
        @NotBlank @Size(max = 128) String branchId,
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 40) String phone,
        @Email @Size(max = 320) String email,
        @Size(max = 4000) String notes,
        @Size(max = 128) String assignedTrainerUserId,
        Boolean archived) {
}
