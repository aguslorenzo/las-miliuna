package com.miliuna.api.media.api;

import com.miliuna.api.media.api.dto.UploadSignatureRequest;
import com.miliuna.api.media.api.dto.UploadSignatureResponse;
import com.miliuna.api.media.service.CloudinarySignatureService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/media")
@Tag(name = "Admin Media", description = "Firmas de subida directa de imágenes hacia Cloudinary")
public class AdminMediaController {

    private final CloudinarySignatureService cloudinarySignatureService;

    public AdminMediaController(CloudinarySignatureService cloudinarySignatureService) {
        this.cloudinarySignatureService = cloudinarySignatureService;
    }

    @PostMapping("/upload-signature")
    @Operation(summary = "Generar firma temporal SHA-1 para subida directa de imágenes a Cloudinary")
    public ResponseEntity<UploadSignatureResponse> createUploadSignature(
            @Valid @RequestBody UploadSignatureRequest request
    ) {
        return ResponseEntity.ok(cloudinarySignatureService.generateUploadSignature(request.target()));
    }
}
