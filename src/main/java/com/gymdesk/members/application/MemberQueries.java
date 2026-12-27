package com.gymdesk.members.application;

import com.gymdesk.members.domain.MemberJpaRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only member views for sibling modules (e.g. reporting) — a deliberate public
 * interface so no module reaches into the members repository. Caller must have bound
 * the tenant context; RLS still confines results to that organization.
 */
@Service
public class MemberQueries {

    private final MemberJpaRepository members;

    public MemberQueries(MemberJpaRepository members) {
        this.members = members;
    }

    /** Minimal member projection for scope-aware aggregation. */
    public record ReportMember(String id, String branchId, String assignedTrainerUserId,
                               String linkedUserId, boolean archived) {}

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public List<ReportMember> membersForReport(String organizationId) {
        return members.findForOrg(organizationId, null, true).stream()
                .map(m -> new ReportMember(m.getId(), m.getBranchId(), m.getAssignedTrainerUserId(),
                        m.getLinkedUserId(), m.isArchived()))
                .toList();
    }
}
