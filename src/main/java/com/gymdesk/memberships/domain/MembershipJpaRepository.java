package com.gymdesk.memberships.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipJpaRepository extends JpaRepository<MembershipEntity, String> {

    /** All terms for a member, most recent first (by start date, then creation). */
    List<MembershipEntity> findByMemberIdOrderByStartDateDescCreatedAtUtcDesc(String memberId);

    List<MembershipEntity> findByOrganizationId(String organizationId);

    @Query("select coalesce(sum(m.priceMinorUnits), 0) from MembershipEntity m where m.memberId = :memberId")
    long totalChargedMinorUnits(@Param("memberId") String memberId);

    @Query("select m.priceCurrency from MembershipEntity m where m.memberId = :memberId order by m.createdAtUtc desc")
    List<String> currenciesFor(@Param("memberId") String memberId);

    boolean existsByIdAndMemberId(String id, String memberId);
}
