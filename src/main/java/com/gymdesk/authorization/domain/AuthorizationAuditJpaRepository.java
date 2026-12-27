package com.gymdesk.authorization.domain;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuthorizationAuditJpaRepository extends JpaRepository<AuthorizationAuditEntity, String> {
}
