package com.smartops.ticketservice.web;

import com.smartops.ticketservice.dto.AttachmentResponse;
import com.smartops.ticketservice.service.AttachmentService;
import com.smartops.ticketservice.support.CurrentUser;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/attachments")
public class AttachmentController {

    private final AttachmentService service;

    public AttachmentController(AttachmentService service) {
        this.service = service;
    }

    @GetMapping
    public List<AttachmentResponse> list(@PathVariable Long ticketId, @AuthenticationPrincipal Jwt jwt) {
        return service.list(ticketId, CurrentUser.from(jwt));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AttachmentResponse upload(@PathVariable Long ticketId, @RequestParam("file") MultipartFile file,
                                     @AuthenticationPrincipal Jwt jwt) {
        return service.upload(ticketId, file, CurrentUser.from(jwt));
    }

    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<Resource> download(@PathVariable Long ticketId, @PathVariable Long attachmentId,
                                             @AuthenticationPrincipal Jwt jwt) {
        AttachmentService.Download download = service.download(ticketId, attachmentId, CurrentUser.from(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.metadata().getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(download.metadata().getFilename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(download.resource());
    }
}
