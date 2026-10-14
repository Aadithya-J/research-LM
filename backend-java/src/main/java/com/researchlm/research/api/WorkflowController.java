package com.researchlm.research.api;

import com.researchlm.research.application.dto.WorkflowDtos;
import com.researchlm.research.application.service.WorkflowApplicationService;
import com.researchlm.shared.security.support.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workflows")
@Validated
@PreAuthorize("hasAnyRole('USER','ADMIN')")
public class WorkflowController {

    private final WorkflowApplicationService workflowService;
    private final CurrentUser currentUser;

    public WorkflowController(WorkflowApplicationService workflowService, CurrentUser currentUser) {
        this.workflowService = workflowService;
        this.currentUser = currentUser;
    }

    @GetMapping("/notebook/{notebookId}")
    public ResponseEntity<List<WorkflowDtos.WorkflowView>> listByNotebook(@PathVariable UUID notebookId,
                                                                          Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        return ResponseEntity.ok(workflowService.listByNotebook(userId, notebookId));
    }

    @GetMapping("/notebook/{notebookId}/latest")
    public ResponseEntity<WorkflowDtos.WorkflowView> latestByNotebook(@PathVariable UUID notebookId,
                                                                      Authentication authentication) {
        UUID userId = currentUser.id(authentication);
        return ResponseEntity.ok(workflowService.latestByNotebook(userId, notebookId));
    }
}
