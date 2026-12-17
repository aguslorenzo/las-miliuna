package com.miliuna.api.order.gateway;

import com.miliuna.api.common.exception.WebhookAuthenticationException;
import com.miliuna.api.order.config.MercadoPagoProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@Component
public class MercadoPagoSignatureValidator {

    private static final String HMAC_SHA256 = "HmacSHA256";

    private final MercadoPagoProperties mpProperties;

    public MercadoPagoSignatureValidator(MercadoPagoProperties mpProperties) {
        this.mpProperties = mpProperties;
    }

    public void validateSignatureOrThrow(String xSignatureHeader, String xRequestIdHeader, String dataId) {
        if (!mpProperties.isWebhookSignatureVerificationEnabled()) {
            return;
        }

        String secret = mpProperties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new WebhookAuthenticationException("El secreto de validación de webhook de MercadoPago no está configurado.");
        }
        if (xSignatureHeader == null || xSignatureHeader.isBlank()) {
            throw new WebhookAuthenticationException("Falta el encabezado de firma x-signature en el webhook.");
        }
        if (dataId == null || dataId.isBlank()) {
            throw new WebhookAuthenticationException("El identificador de datos del webhook (data.id) es inválido.");
        }

        String ts = null;
        String v1 = null;

        for (String part : xSignatureHeader.split(",")) {
            String trimmed = part.trim();
            int eqIdx = trimmed.indexOf('=');
            if (eqIdx <= 0) {
                continue;
            }
            String key = trimmed.substring(0, eqIdx).trim();
            String val = trimmed.substring(eqIdx + 1).trim();
            if ("ts".equals(key)) {
                ts = val;
            } else if ("v1".equals(key)) {
                v1 = val.toLowerCase();
            }
        }

        if (ts == null || ts.isBlank() || v1 == null || v1.isBlank()) {
            throw new WebhookAuthenticationException("El encabezado x-signature no contiene los parámetros ts y v1 requeridos.");
        }

        String normalizedDataId = dataId.trim().toLowerCase(java.util.Locale.ROOT);
        byte[] receivedSignatureBytes = v1.getBytes(StandardCharsets.UTF_8);

        if (xRequestIdHeader != null && !xRequestIdHeader.isBlank()) {
            String manifestWithReqId = buildManifest(normalizedDataId, xRequestIdHeader.trim(), ts);
            byte[] expectedWithReqId = computeHmacHex(secret, manifestWithReqId).getBytes(StandardCharsets.UTF_8);
            if (MessageDigest.isEqual(expectedWithReqId, receivedSignatureBytes)) {
                return;
            }
        }

        String manifestWithoutReqId = buildManifest(normalizedDataId, null, ts);
        byte[] expectedWithoutReqId = computeHmacHex(secret, manifestWithoutReqId).getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(expectedWithoutReqId, receivedSignatureBytes)) {
            return;
        }

        throw new WebhookAuthenticationException("La firma criptográfica x-signature del webhook no es válida.");
    }

    public static String buildManifest(String dataId, String requestId, String ts) {
        String normalizedDataId = dataId != null ? dataId.trim().toLowerCase(java.util.Locale.ROOT) : "";
        StringBuilder sb = new StringBuilder();
        sb.append("id:").append(normalizedDataId).append(";");
        if (requestId != null && !requestId.isBlank()) {
            sb.append("request-id:").append(requestId).append(";");
        }
        sb.append("ts:").append(ts).append(";");
        return sb.toString();
    }

    public static String computeHmacHex(String secret, String manifest) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256);
            mac.init(keySpec);
            byte[] rawHmac = mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (Exception ex) {
            throw new IllegalStateException("Error al calcular HMAC-SHA256 para webhook de MercadoPago", ex);
        }
    }
}
