package com.gymdesk.payments.application;

import com.gymdesk.authorization.application.AccessContext;
import com.gymdesk.authorization.application.AuditService;
import com.gymdesk.members.application.MemberLocator;
import com.gymdesk.members.domain.MemberEntity;
import com.gymdesk.memberships.application.MembershipQueries;
import com.gymdesk.payments.api.PaymentDto;
import com.gymdesk.payments.api.RecordPaymentRequest;
import com.gymdesk.payments.domain.IdempotencyRecordEntity;
import com.gymdesk.payments.domain.IdempotencyRecordJpaRepository;
import com.gymdesk.payments.domain.PaymentEntity;
import com.gymdesk.payments.domain.PaymentJpaRepository;
import com.gymdesk.security.CurrentUser;
import com.gymdesk.shared.error.AccessDeniedAppException;
import com.gymdesk.shared.error.ConflictException;
import com.gymdesk.shared.error.ErrorCode;
import com.gymdesk.shared.error.NotFoundException;
import com.gymdesk.shared.error.ValidationAppException;
import com.gymdesk.shared.money.MoneyDto;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Payment records and dues computation, with idempotent recording. */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String OPERATION = "payment.record";
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9._:-]{1,200}");
    private static final String DEFAULT_CURRENCY = "INR";

    private final PaymentJpaRepository payments;
    private final IdempotencyRecordJpaRepository idempotency;
    private final MembershipQueries membershipQueries;
    private final MemberLocator locator;
    private final AuditService audit;
    private final CurrentUser currentUser;
    private final Clock clock;

    public PaymentService(PaymentJpaRepository payments, IdempotencyRecordJpaRepository idempotency,
                          MembershipQueries membershipQueries, MemberLocator locator,
                          AuditService audit, CurrentUser currentUser, Clock clock) {
        this.payments = payments;
        this.idempotency = idempotency;
        this.membershipQueries = membershipQueries;
        this.locator = locator;
        this.audit = audit;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> forMember(String memberId) {
        MemberLocator.Located located = locator.locate(memberId);
        authorizeRead(located, "payments.read");
        return payments.findByMemberIdOrderByDateDescCreatedAtUtcDesc(memberId).stream()
                .map(PaymentDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MoneyDto dues(String memberId) {
        MemberLocator.Located located = locator.locate(memberId);
        authorizeRead(located, "dues.read");
        return computeDues(memberId);
    }

    @Transactional
    public PaymentDto record(String memberId, RecordPaymentRequest req, String idempotencyKey) {
        MemberLocator.Located located = locator.locate(memberId);
        AccessContext ctx = located.access();
        ctx.require("payments.record");
        MemberEntity member = located.member();
        ctx.requireBranch(member.getBranchId());

        if (req.membershipId() != null
                && !membershipQueries.membershipBelongsToMember(req.membershipId(), memberId)) {
            throw new ValidationAppException("Membership does not belong to this member");
        }

        String key = normalizeKey(idempotencyKey);
        String fingerprint = fingerprint(memberId, req);
        if (key != null) {
            Optional<IdempotencyRecordEntity> existing = idempotency
                    .findByOrganizationIdAndActorUserIdAndOperationAndIdempotencyKey(
                            located.organizationId(), ctx.userId(), OPERATION, key);
            if (existing.isPresent()) {
                if (!existing.get().getRequestFingerprint().equals(fingerprint)) {
                    throw new ConflictException(ErrorCode.IDEMPOTENCY_CONFLICT,
                            "Idempotency key already used with a different request");
                }
                PaymentEntity recorded = payments.findById(existing.get().getResponseEntityId())
                        .orElseThrow(() -> new NotFoundException("Recorded payment not found"));
                return PaymentDto.from(recorded);
            }
        }

        PaymentEntity payment = new PaymentEntity(
                "pay." + UUID.randomUUID(),
                memberId,
                req.membershipId(),
                located.organizationId(),
                member.getBranchId(),
                req.amount().minorUnits(),
                req.amount().currencyCode(),
                req.method(),
                req.date(),
                ctx.userId(),
                clock.instant(),
                blankToNull(req.note()));
        payments.save(payment);

        if (key != null) {
            // Unique (org, actor, operation, key) collapses concurrent retries to one
            // side effect: a racing duplicate fails this insert and rolls the whole
            // transaction (including the payment) back.
            idempotency.saveAndFlush(new IdempotencyRecordEntity(
                    "idem." + UUID.randomUUID(), key, located.organizationId(), ctx.userId(),
                    OPERATION, fingerprint, payment.getId(), clock.instant()));
        }

        audit.record(ctx.userId(), "payment.recorded", "payment", payment.getId(),
                located.organizationId(), member.getBranchId(),
                "amount=" + payment.getAmountMinorUnits() + payment.getAmountCurrency(), "success");
        log.info("event=payment.recorded organizationId={} outcome=success", located.organizationId());
        return PaymentDto.from(payment);
    }

    /** Dues = Σ charged across terms − Σ payments, clamped at 0. */
    private MoneyDto computeDues(String memberId) {
        long charged = membershipQueries.totalChargedMinorUnits(memberId);
        long paid = payments.totalPaidMinorUnits(memberId);
        long dues = Math.max(0, charged - paid);
        String currency = membershipQueries.currencyFor(memberId);
        if (currency == null) {
            currency = DEFAULT_CURRENCY;
        }
        return MoneyDto.of(dues, currency);
    }

    private void authorizeRead(MemberLocator.Located located, String staffPermission) {
        AccessContext ctx = located.access();
        MemberEntity m = located.member();
        boolean staff = ctx.can(staffPermission)
                && ctx.canSeeMember(m.getBranchId(), m.getAssignedTrainerUserId(), m.getLinkedUserId());
        boolean self = ctx.can("self.payments.read")
                && currentUser.requireUserId().equals(m.getLinkedUserId());
        if (!staff && !self) {
            throw new AccessDeniedAppException("Not permitted to view this member's payments");
        }
    }

    private String normalizeKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        String trimmed = key.trim();
        if (!IDEMPOTENCY_KEY.matcher(trimmed).matches()) {
            throw new ValidationAppException("Idempotency-Key format is invalid");
        }
        return trimmed;
    }

    private static String fingerprint(String memberId, RecordPaymentRequest req) {
        String raw = String.join("|",
                memberId,
                String.valueOf(req.membershipId()),
                String.valueOf(req.amount().minorUnits()),
                req.amount().currencyCode(),
                req.method(),
                String.valueOf(req.date()),
                String.valueOf(req.note()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
