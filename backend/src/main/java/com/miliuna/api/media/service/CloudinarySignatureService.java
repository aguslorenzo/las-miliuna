package com.miliuna.api.media.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.MediaStorageNotConfiguredException;
import com.miliuna.api.media.api.dto.UploadSignatureResponse;
import com.miliuna.api.media.config.CloudinaryProperties;
import com.miliuna.api.media.domain.MediaUploadTarget;
import com.miliuna.api.store.domain.Store;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Service
public class CloudinarySignatureService {

    private static final String CLOUDINARY_UPLOAD_URL_TEMPLATE = "https://api.cloudinary.com/v1_1/%s/image/upload";

    private final CloudinaryProperties properties;
    private final StoreContextResolver storeContextResolver;
    private final Clock clock;

    @Autowired
    public CloudinarySignatureService(
            CloudinaryProperties properties,
            StoreContextResolver storeContextResolver
    ) {
        this(properties, storeContextResolver, Clock.systemUTC());
    }

    CloudinarySignatureService(
            CloudinaryProperties properties,
            StoreContextResolver storeContextResolver,
            Clock clock
    ) {
        this.properties = properties;
        this.storeContextResolver = storeContextResolver;
        this.clock = clock;
    }

    public UploadSignatureResponse generateUploadSignature(MediaUploadTarget target) {
        if (target == null) {
            throw new IllegalArgumentException("El destino de la imagen (target) es obligatorio.");
        }
        if (!properties.isConfigured()) {
            throw new MediaStorageNotConfiguredException(
                    "El almacenamiento de imágenes (Cloudinary) no está configurado en el servidor."
            );
        }

        Store store = storeContextResolver.resolveAdminStore();
        String cloudName = properties.getCloudName().trim();
        String apiKey = properties.getApiKey().trim();
        String apiSecret = properties.getApiSecret().trim();

        String folder = buildFolder(properties.getBaseFolder(), store.getSlug(), target.folderSegment());
        long timestamp = clock.instant().getEpochSecond();

        // Sign strictly `folder` and `timestamp` in alphabetical order:
        // "folder=<folder>&timestamp=<timestamp><apiSecret>"
        String signature = signFolderAndTimestamp(folder, timestamp, apiSecret);
        String uploadUrl = String.format(CLOUDINARY_UPLOAD_URL_TEMPLATE, cloudName);

        return new UploadSignatureResponse(
                cloudName,
                apiKey,
                timestamp,
                signature,
                folder,
                uploadUrl
        );
    }

    static String signFolderAndTimestamp(String folder, long timestamp, String apiSecret) {
        String payload = "folder=" + folder + "&timestamp=" + timestamp + apiSecret;
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            byte[] digest = sha1.digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algoritmo SHA-1 no disponible en el runtime JVM.", ex);
        }
    }

    private String buildFolder(String baseFolder, String storeSlug, String targetSegment) {
        List<String> segments = new ArrayList<>();
        addSanitizedSegment(segments, baseFolder);
        addSanitizedSegment(segments, storeSlug);
        addSanitizedSegment(segments, targetSegment);
        return String.join("/", segments);
    }

    private void addSanitizedSegment(List<String> segments, String raw) {
        if (raw == null) {
            return;
        }
        String sanitized = raw.trim().replaceAll("^/+|/+$", "");
        if (!sanitized.isEmpty()) {
            segments.add(sanitized);
        }
    }
}
