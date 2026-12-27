package com.gymdesk.memberships.domain;

/** Derived status of a member's current term. Never stored; always computed. */
public enum MembershipStatus {
    active,
    expiringSoon,
    expired,
    noMembership,
    archived
}
