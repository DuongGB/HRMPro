package com.hrmpro.module.knowledge.controller;

import com.hrmpro.common.dto.ApiResponse;
import com.hrmpro.module.auth.entity.UserPrincipal;
import com.hrmpro.module.knowledge.dto.KnowledgeDocumentDto;
import com.hrmpro.module.knowledge.service.KnowledgeDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeDocumentService documentService;

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF')")
    public ResponseEntity<ApiResponse<KnowledgeDocumentDto>> uploadDocument(
            @RequestParam String title,
            @RequestParam(defaultValue = "POLICY") String category,
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal principal) {
        KnowledgeDocumentDto dto = documentService.uploadDocument(
                title,
                category,
                file,
                principal != null ? principal.getEmployeeId() : null
        );
        return ResponseEntity.ok(ApiResponse.ok(dto));
    }

    @GetMapping("/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_STAFF')")
    public ResponseEntity<ApiResponse<List<KnowledgeDocumentDto>>> listDocuments() {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listDocuments()));
    }
}
