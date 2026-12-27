package com.gymdesk.plans.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanJpaRepository extends JpaRepository<PlanEntity, String> {

    List<PlanEntity> findByOrganizationIdOrderByName(String organizationId);

    List<PlanEntity> findByOrganizationIdAndActiveTrueOrderByName(String organizationId);

    Optional<PlanEntity> findByIdAndOrganizationId(String id, String organizationId);
}
