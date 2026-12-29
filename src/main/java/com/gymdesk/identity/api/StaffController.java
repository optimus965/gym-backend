package com.gymdesk.identity.api;

import com.gymdesk.identity.application.StaffService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Staff directory + invitation endpoints. Every call is authenticated (SecurityConfig) and
 * additionally requires {@code staff.manage} in the target organization, enforced in the service.
 * Role assignment/revocation for existing staff uses the pre-existing {@code /assignments} API.
 */
@RestController
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping("/orgs/{orgId}/staff")
    public List<StaffMemberDto> listStaff(@PathVariable("orgId") String orgId) {
        return staffService.directory(orgId);
    }

    /** The org's assignable trainers (for the member form). Requires {@code members.read}. */
    @GetMapping("/orgs/{orgId}/trainers")
    public List<UserDto> listTrainers(@PathVariable("orgId") String orgId) {
        return staffService.assignableTrainers(orgId);
    }

    @GetMapping("/orgs/{orgId}/invitations")
    public List<StaffInvitationDto> listInvitations(@PathVariable("orgId") String orgId,
                                                    @RequestParam(value = "status", required = false) String status) {
        return staffService.list(orgId, status);
    }

    @PostMapping("/orgs/{orgId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public StaffInvitationDto invite(@PathVariable("orgId") String orgId,
                                     @Valid @RequestBody CreateInvitationRequest request) {
        return staffService.invite(orgId, request);
    }

    @PostMapping("/invitations/{id}/resend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resend(@PathVariable("id") String id) {
        staffService.resend(id);
    }

    @DeleteMapping("/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable("id") String id) {
        staffService.revoke(id);
    }
}
