package com.gymdesk.identity.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffInvitationJpaRepository extends JpaRepository<StaffInvitationEntity, String> {

    /** All invitations in an organization, newest first (for the org's invitation list). */
    List<StaffInvitationEntity> findByOrganizationIdOrderByCreatedAtUtcDesc(String organizationId);

    /** Invitations in an organization for an email in a given status (duplicate-pending check). */
    List<StaffInvitationEntity> findByOrganizationIdAndEmailIgnoreCaseAndStatus(
            String organizationId, String email, String status);

    /** Invitations in a given status for an email across organizations (acceptance lookup). */
    List<StaffInvitationEntity> findByEmailIgnoreCaseAndStatus(String email, String status);
}
