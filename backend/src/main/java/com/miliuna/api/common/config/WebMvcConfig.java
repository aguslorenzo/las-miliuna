package com.miliuna.api.common.config;

import com.miliuna.api.common.guard.StoreOperationalModeInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final StoreOperationalModeInterceptor storeOperationalModeInterceptor;

    public WebMvcConfig(StoreOperationalModeInterceptor storeOperationalModeInterceptor) {
        this.storeOperationalModeInterceptor = storeOperationalModeInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(storeOperationalModeInterceptor)
                .addPathPatterns("/api/v1/public/**");
    }
}
