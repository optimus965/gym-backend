package com.gymdesk.members.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberJpaRepository extends JpaRepository<MemberEntity, String> {

    Optional<MemberEntity> findByIdAndOrganizationId(String id, String organizationId);

    /**
     * Pessimistic write lock on a member row, used to serialize concurrent
     * membership renewals/creations for the same member (prevents duplicate overlapping
     * terms from racing requests).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberEntity m where m.id = :id and m.organizationId = :orgId")
    Optional<MemberEntity> findForUpdate(@Param("id") String id, @Param("orgId") String orgId);

    /**
     * Members in an organization, with optional branch filter and archived inclusion.
     * Row-level security additionally confines the result to the bound tenant; permission
     * data-scope is applied by the caller.
     */
    @Query("""
            select m from MemberEntity m
            where m.organizationId = :orgId
              and (:includeArchived = true or m.archived = false)
              and (:branchId is null or m.branchId = :branchId)
            order by lower(m.name)
            """)
    List<MemberEntity> findForOrg(@Param("orgId") String orgId,
                                  @Param("branchId") String branchId,
                                  @Param("includeArchived") boolean includeArchived);

    /**
     * As {@link #findForOrg} but with a case-insensitive name/phone search. {@code q}
     * must be non-null (callers route the no-search case through {@link #findForOrg} so a
     * null term never enters a SQL string function).
     */
    @Query("""
            select m from MemberEntity m
            where m.organizationId = :orgId
              and (:includeArchived = true or m.archived = false)
              and (:branchId is null or m.branchId = :branchId)
              and (lower(m.name) like lower(concat('%', :q, '%'))
                   or m.phone like concat('%', :q, '%'))
            order by lower(m.name)
            """)
    List<MemberEntity> searchForOrg(@Param("orgId") String orgId,
                                    @Param("branchId") String branchId,
                                    @Param("q") String q,
                                    @Param("includeArchived") boolean includeArchived);
}
