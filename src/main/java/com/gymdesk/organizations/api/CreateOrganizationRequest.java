package com.gymdesk.organizations.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Self-service onboarding payload: the founding owner creates their organization and its
 * first branch in one call. Identity comes from the validated Cognito token ({@code sub});
 * the owner's display name and email seed the account record when it does not exist yet.
 * Currency and timezone are optional and fall back to the platform defaults.
 */
public record CreateOrganizationRequest(
        @NotBlank @Size(max = 200) String name,
        @NotBlank @Size(max = 200) String ownerDisplayName,
        @NotBlank @Email @Size(max = 320) String ownerEmail,
        @NotBlank @Size(max = 200) String firstBranchName,
        @Size(max = 120) String firstBranchCity,
        @Pattern(regexp = "^[A-Z]{3}$", message = "currencyCode must be a 3-letter ISO code")
        String currencyCode,
        @Size(max = 64) String timezone) {
}
