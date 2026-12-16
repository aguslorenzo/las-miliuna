package com.miliuna.api.media.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.MediaStorageNotConfiguredException;
import com.miliuna.api.media.api.dto.UploadSignatureResponse;
import com.miliuna.api.media.config.CloudinaryProperties;
import com.miliuna.api.media.domain.MediaUploadTarget;
import com.miliuna.api.store.domain.Store;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CloudinarySignatureServiceTest {

    @Mock
    private StoreContextResolver storeContextResolver;

    @Test
    void generatesDeterministicSha1SignatureUsingOnlyFolderAndTimestamp() throws Exception {
        CloudinaryProperties properties = new CloudinaryProperties();
        properties.setCloudName("demo-cloud");
        properties.setApiKey("1234567890");
        properties.setApiSecret("super-secret-key");
        properties.setBaseFolder("/las-miliuna/");

        Store store = new Store();
        store.setSlug("las-mili-y-una");
        when(storeContextResolver.resolveAdminStore()).thenReturn(store);

        Instant fixedNow = Instant.ofEpochSecond(1765900000L);
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        CloudinarySignatureService service = new CloudinarySignatureService(properties, storeContextResolver, fixedClock);

        UploadSignatureResponse response = service.generateUploadSignature(MediaUploadTarget.PRODUCTS);

        String expectedFolder = "las-miliuna/las-mili-y-una/products";
        String expectedPayload = "folder=" + expectedFolder + "&timestamp=1765900000super-secret-key";
        String expectedSignature = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(expectedPayload.getBytes(StandardCharsets.UTF_8))
        );

        assertThat(response.cloudName()).isEqualTo("demo-cloud");
        assertThat(response.apiKey()).isEqualTo("1234567890");
        assertThat(response.timestamp()).isEqualTo(1765900000L);
        assertThat(response.folder()).isEqualTo(expectedFolder);
        assertThat(response.signature()).isEqualTo(expectedSignature);
        assertThat(response.uploadUrl()).isEqualTo("https://api.cloudinary.com/v1_1/demo-cloud/image/upload");
    }

    @Test
    void supportsMerchantTargetFolder() {
        CloudinaryProperties properties = new CloudinaryProperties();
        properties.setCloudName("demo-cloud");
        properties.setApiKey("key");
        properties.setApiSecret("secret");
        properties.setBaseFolder("");

        Store store = new Store();
        store.setSlug("las-mili-y-una");
        when(storeContextResolver.resolveAdminStore()).thenReturn(store);

        Clock fixedClock = Clock.fixed(Instant.ofEpochSecond(1700000000L), ZoneOffset.UTC);
        CloudinarySignatureService service = new CloudinarySignatureService(properties, storeContextResolver, fixedClock);

        UploadSignatureResponse response = service.generateUploadSignature(MediaUploadTarget.MERCHANTS);

        assertThat(response.folder()).isEqualTo("las-mili-y-una/merchants");
        assertThat(response.signature()).hasSize(40);
    }

    @Test
    void throwsMediaStorageNotConfiguredWhenCredentialsMissing() {
        CloudinaryProperties properties = new CloudinaryProperties();
        properties.setCloudName("demo-cloud");
        properties.setApiKey("");
        properties.setApiSecret("");

        CloudinarySignatureService service = new CloudinarySignatureService(
                properties, storeContextResolver, Clock.systemUTC()
        );

        assertThatThrownBy(() -> service.generateUploadSignature(MediaUploadTarget.PRODUCTS))
                .isInstanceOf(MediaStorageNotConfiguredException.class)
                .hasMessageContaining("Cloudinary");
    }
}
