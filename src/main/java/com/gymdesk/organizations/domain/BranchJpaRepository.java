package com.gymdesk.organizations.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BranchJpaRepository extends JpaRepository<BranchEntity, String> {

    List<BranchEntity> findByOrganizationIdOrderByName(String organizationId);

    Optional<BranchEntity> findByIdAndOrganizationId(String id, String organizationId);
}
