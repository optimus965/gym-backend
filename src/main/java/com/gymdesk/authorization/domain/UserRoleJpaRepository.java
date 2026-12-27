package com.gymdesk.authorization.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRoleJpaRepository extends JpaRepository<UserRoleEntity, String> {

    List<UserRoleEntity> findByUserId(String userId);

    List<UserRoleEntity> findByRoleId(String roleId);

    List<UserRoleEntity> findByOrganizationIdOrderByUserId(String organizationId);

    boolean existsByRoleId(String roleId);

    /**
     * Locks every grant of {@code roleId} in {@code organizationId} for update. Used
     * to serialize owner revocation/transfer so two concurrent revokes cannot both
     * observe "another owner remains" and together drop the org to zero owners
     * (CLAUDE.md §6: protect owner changes with locks).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ur from UserRoleEntity ur where ur.roleId = :roleId and ur.organizationId = :orgId")
    List<UserRoleEntity> lockByRoleIdAndOrganizationId(@Param("roleId") String roleId,
                                                       @Param("orgId") String orgId);
}
