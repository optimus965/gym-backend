package com.gymdesk.authorization.api;

import com.gymdesk.authorization.application.RoleService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Role administration endpoints. */
@RestController
public class RoleController {

    private final RoleService roleService;

    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    @GetMapping("/orgs/{orgId}/roles")
    public List<RoleDto> list(@PathVariable("orgId") String orgId) {
        return roleService.list(orgId);
    }

    @PostMapping("/orgs/{orgId}/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public RoleDto clone(@PathVariable("orgId") String orgId, @Valid @RequestBody CloneRoleRequest request) {
        return roleService.clone(orgId, request.sourceRoleId(), request.name());
    }

    @PutMapping("/roles/{id}/permissions")
    public RoleDto updatePermissions(@PathVariable("id") String id,
                                     @Valid @RequestBody UpdatePermissionsRequest request) {
        return roleService.updatePermissions(id, request.permissions());
    }

    @DeleteMapping("/roles/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        roleService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/orgs/{orgId}/assignments")
    public List<RoleAssignmentDto> listAssignments(@PathVariable("orgId") String orgId) {
        return roleService.listAssignments(orgId);
    }

    @PostMapping("/orgs/{orgId}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public RoleAssignmentDto assign(@PathVariable("orgId") String orgId,
                                    @Valid @RequestBody AssignRoleRequest request) {
        return roleService.assign(orgId, request);
    }

    @DeleteMapping("/assignments/{id}")
    public ResponseEntity<Void> revoke(@PathVariable("id") String id) {
        roleService.revoke(id);
        return ResponseEntity.noContent().build();
    }
}
