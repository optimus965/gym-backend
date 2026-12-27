package com.gymdesk.payments.api;

import com.gymdesk.payments.application.PaymentService;
import com.gymdesk.shared.money.MoneyDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Payment and dues endpoints under a member. */
@RestController
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/members/{id}/payments")
    public List<PaymentDto> forMember(@PathVariable("id") String memberId) {
        return paymentService.forMember(memberId);
    }

    @GetMapping("/members/{id}/dues")
    public MoneyDto dues(@PathVariable("id") String memberId) {
        return paymentService.dues(memberId);
    }

    @PostMapping("/members/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentDto record(@PathVariable("id") String memberId,
                             @Valid @RequestBody RecordPaymentRequest request,
                             @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
        return paymentService.record(memberId, request, idempotencyKey);
    }
}
