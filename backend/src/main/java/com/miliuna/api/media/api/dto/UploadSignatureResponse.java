package com.miliuna.api.media.api.dto;

public record UploadSignatureResponse(
        String cloudName,
        String apiKey,
        long timestamp,
        String signature,
        String folder,
        String uploadUrl
) {
}
