package com.gymdesk.members.api;

import com.gymdesk.members.application.MemberService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Member directory endpoints. */
@RestController
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @GetMapping("/orgs/{orgId}/members")
    public List<MemberDto> list(@PathVariable("orgId") String orgId,
                                @RequestParam(name = "branchId", required = false) String branchId,
                                @RequestParam(name = "q", required = false) String q,
                                @RequestParam(name = "includeArchived", defaultValue = "false") boolean includeArchived) {
        return memberService.list(orgId, branchId, q, includeArchived);
    }

    @PostMapping("/orgs/{orgId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberDto create(@PathVariable("orgId") String orgId,
                            @Valid @RequestBody CreateMemberRequest request) {
        return memberService.create(orgId, request);
    }

    /** Convenience detail endpoint (the self-service member fetches their own record). */
    @GetMapping("/members/{id}")
    public MemberDto get(@PathVariable("id") String id) {
        return memberService.get(id);
    }

    @PutMapping("/members/{id}")
    public MemberDto update(@PathVariable("id") String id,
                            @Valid @RequestBody UpdateMemberRequest request) {
        return memberService.update(id, request);
    }

    @PostMapping("/members/{id}/archive")
    public ResponseEntity<Void> archive(@PathVariable("id") String id,
                                        @Valid @RequestBody ArchiveRequest request) {
        memberService.setArchived(id, request.archived());
        return ResponseEntity.noContent().build();
    }
}
