package com.gymdesk.organizations.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationJpaRepository extends JpaRepository<OrganizationEntity, String> {
}
