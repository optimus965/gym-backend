package com.gymdesk.authorization.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleJpaRepository extends JpaRepository<RoleEntity, String> {

    List<RoleEntity> findByProtectedRoleTrue();

    List<RoleEntity> findByOrganizationId(String organizationId);

    boolean existsByOrganizationIdAndNameIgnoreCase(String organizationId, String name);
}
