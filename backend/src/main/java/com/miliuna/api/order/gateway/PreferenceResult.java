package com.miliuna.api.order.gateway;

public record PreferenceResult(
        String preferenceId,
        String checkoutUrl
) {
}
