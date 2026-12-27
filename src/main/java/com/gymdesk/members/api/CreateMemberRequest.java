package com.gymdesk.members.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Create-member payload (organization comes from the path). */
public record CreateMemberRequest(
        @NotBlank @Size(max = 128) String branchId,
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 40) String phone,
        @Email @Size(max = 320) String email,
        @Size(max = 4000) String notes,
        @Size(max = 128) String assignedTrainerUserId) {
}
