package com.miliuna.api.media.api;

import com.miliuna.api.auth.config.SecurityConfig;
import com.miliuna.api.common.exception.GlobalExceptionHandler;
import com.miliuna.api.common.exception.MediaStorageNotConfiguredException;
import com.miliuna.api.common.guard.StoreOperationalModeInterceptor;
import com.miliuna.api.media.api.dto.UploadSignatureResponse;
import com.miliuna.api.media.domain.MediaUploadTarget;
import com.miliuna.api.media.service.CloudinarySignatureService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AdminMediaController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class AdminMediaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CloudinarySignatureService cloudinarySignatureService;

    @MockitoBean
    private StoreOperationalModeInterceptor storeOperationalModeInterceptor;

    @Test
    void rejectsUnauthenticatedRequestsWith401() throws Exception {
        mockMvc.perform(post("/api/v1/admin/media/upload-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"products\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsNonAdminUsersWith403() throws Exception {
        mockMvc.perform(post("/api/v1/admin/media/upload-signature")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MERCHANT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"products\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsSignatureForAuthenticatedAdmin() throws Exception {
        when(cloudinarySignatureService.generateUploadSignature(MediaUploadTarget.PRODUCTS))
                .thenReturn(new UploadSignatureResponse(
                        "demo-cloud",
                        "123456",
                        1765900000L,
                        "abcdef1234567890abcdef1234567890abcdef12",
                        "las-miliuna/las-mili-y-una/products",
                        "https://api.cloudinary.com/v1_1/demo-cloud/image/upload"
                ));

        mockMvc.perform(post("/api/v1/admin/media/upload-signature")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"products\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cloudName").value("demo-cloud"))
                .andExpect(jsonPath("$.apiKey").value("123456"))
                .andExpect(jsonPath("$.timestamp").value(1765900000))
                .andExpect(jsonPath("$.signature").value("abcdef1234567890abcdef1234567890abcdef12"))
                .andExpect(jsonPath("$.folder").value("las-miliuna/las-mili-y-una/products"))
                .andExpect(jsonPath("$.uploadUrl").value("https://api.cloudinary.com/v1_1/demo-cloud/image/upload"));
    }

    @Test
    void returns503WhenCloudinaryIsNotConfigured() throws Exception {
        when(cloudinarySignatureService.generateUploadSignature(MediaUploadTarget.MERCHANTS))
                .thenThrow(new MediaStorageNotConfiguredException("Cloudinary no configurado"));

        mockMvc.perform(post("/api/v1/admin/media/upload-signature")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"merchants\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errorCode").value("MEDIA_STORAGE_NOT_CONFIGURED"));
    }

    @Test
    void returns400WhenTargetIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/admin/media/upload-signature")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }
}
