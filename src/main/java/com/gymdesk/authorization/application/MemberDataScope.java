package com.gymdesk.authorization.application;

/**
 * How far a grant can see member records, independent of its action permissions.
 * Ordinal order is significant: a user's effective scope is the maximum across
 * their applicable grants (none &lt; selfOnly &lt; assigned &lt; all).
 */
public enum MemberDataScope {
    NONE,
    SELF_ONLY,
    ASSIGNED,
    ALL;

    public MemberDataScope max(MemberDataScope other) {
        return this.ordinal() >= other.ordinal() ? this : other;
    }
}
