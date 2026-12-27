package com.gymdesk.payments.application;

import com.gymdesk.payments.domain.PaymentJpaRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only payment views for sibling modules (e.g. reporting). Caller must have bound
 * the tenant context; RLS confines results to the organization.
 */
@Service
public class PaymentQueries {

    private final PaymentJpaRepository payments;

    public PaymentQueries(PaymentJpaRepository payments) {
        this.payments = payments;
    }

    /** A payment's branch and amount, for scope-aware totals. */
    public record PaymentAmount(String branchId, long amountMinorUnits, String currency) {}

    @Transactional(propagation = Propagation.MANDATORY, readOnly = true)
    public List<PaymentAmount> inRange(String organizationId, LocalDate from, LocalDate to) {
        return payments.inRange(organizationId, from, to).stream()
                .map(p -> new PaymentAmount(p.getBranchId(), p.getAmountMinorUnits(), p.getAmountCurrency()))
                .toList();
    }
}
