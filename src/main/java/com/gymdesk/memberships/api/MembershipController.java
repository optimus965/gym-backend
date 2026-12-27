package com.gymdesk.memberships.api;

import com.gymdesk.memberships.application.MembershipService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Membership term endpoints under a member. */
@RestController
public class MembershipController {

    private final MembershipService membershipService;

    public MembershipController(MembershipService membershipService) {
        this.membershipService = membershipService;
    }

    @GetMapping("/members/{id}/memberships")
    public List<MembershipDto> history(@PathVariable("id") String memberId) {
        return membershipService.history(memberId);
    }

    @PostMapping("/members/{id}/memberships")
    @ResponseStatus(HttpStatus.CREATED)
    public MembershipDto create(@PathVariable("id") String memberId,
                                @Valid @RequestBody CreateMembershipRequest request) {
        return membershipService.create(memberId, request.planId(), request.startDate());
    }

    @PostMapping("/members/{id}/memberships/renew")
    @ResponseStatus(HttpStatus.CREATED)
    public MembershipDto renew(@PathVariable("id") String memberId,
                               @Valid @RequestBody RenewMembershipRequest request) {
        return membershipService.renew(memberId, request.planId(), request.renewalDate());
    }
}
