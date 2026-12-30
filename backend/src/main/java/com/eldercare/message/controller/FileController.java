package com.eldercare.message.controller;

import com.eldercare.common.ApiResponse;
import com.eldercare.message.dto.MessageDtos.FileVO;
import com.eldercare.message.entity.FileAsset;
import com.eldercare.message.service.FileStorageService;
import com.eldercare.user.enums.Role;
import com.eldercare.user.security.CurrentUserContext;
import com.eldercare.user.security.RequireRole;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/message/files")
@RequireRole({Role.ELDER, Role.FAMILY, Role.DOCTOR})
public class FileController {
    private final FileStorageService service;

    public FileController(FileStorageService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<FileVO> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.upload(CurrentUserContext.get(), file));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> read(@PathVariable Long id) {
        return resourceResponse(id, false);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        return resourceResponse(id, true);
    }

    private ResponseEntity<Resource> resourceResponse(Long id, boolean attachment) {
        FileAsset asset = service.checkReadable(CurrentUserContext.get(), id);
        Resource resource = service.loadResource(asset);
        String encoded = URLEncoder.encode(asset.getOriginalName(), StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = (attachment ? "attachment" : "inline") + "; filename*=UTF-8''" + encoded;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, service.contentType(asset))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(resource);
    }
}