package com.gymdesk.payments.domain;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, String> {

    List<PaymentEntity> findByMemberIdOrderByDateDescCreatedAtUtcDesc(String memberId);

    @Query("select coalesce(sum(p.amountMinorUnits), 0) from PaymentEntity p where p.memberId = :memberId")
    long totalPaidMinorUnits(@Param("memberId") String memberId);

    @Query("""
            select p from PaymentEntity p
            where p.organizationId = :orgId and p.date >= :from and p.date <= :to
            """)
    List<PaymentEntity> inRange(@Param("orgId") String orgId,
                                @Param("from") LocalDate from,
                                @Param("to") LocalDate to);
}
