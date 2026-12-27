package com.gymdesk.members.api;

import jakarta.validation.constraints.NotNull;

/** Archive/restore toggle for a member. */
public record ArchiveRequest(@NotNull Boolean archived) {
}
