package com.miliuna.api.common.guard;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.StoreWebPausedException;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class StoreOperationalModeInterceptor implements HandlerInterceptor {

    private final StoreContextResolver storeContextResolver;

    public StoreOperationalModeInterceptor(StoreContextResolver storeContextResolver) {
        this.storeContextResolver = storeContextResolver;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        boolean requiresOnlineOpen =
                AnnotationUtils.findAnnotation(handlerMethod.getMethod(), RequireOnlineStoreOpen.class) != null
                        || AnnotationUtils.findAnnotation(handlerMethod.getBeanType(), RequireOnlineStoreOpen.class) != null;

        if (!requiresOnlineOpen) {
            return true;
        }

        Store store = storeContextResolver.resolvePublicStore(request);
        if (store.getOperationalMode() == OperationalMode.POS_OPEN_WEB_PAUSED) {
            throw new StoreWebPausedException(
                    "La tienda online '" + store.getName() + "' se encuentra pausada temporalmente mientras atendemos en el local físico."
            );
        }

        return true;
    }
}
