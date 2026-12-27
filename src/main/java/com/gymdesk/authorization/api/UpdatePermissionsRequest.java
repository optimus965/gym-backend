package com.gymdesk.authorization.api;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Replace a custom role's permissions (custom roles only). */
public record UpdatePermissionsRequest(@NotNull List<String> permissions) {
}
