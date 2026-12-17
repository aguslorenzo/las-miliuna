import { apiFetch } from "./client";

export function getStoreStatus(signal) {
  return apiFetch("/api/v1/public/store/status", { signal });
}

export function getPublicCategories(signal) {
  return apiFetch("/api/v1/public/catalog/categories", { signal });
}

export function getPublicMerchants(signal) {
  return apiFetch("/api/v1/public/catalog/merchants", { signal });
}

export function getPublicProducts(params = {}, signal) {
  const searchParams = new URLSearchParams();

  if (params.categoryId) {
    searchParams.set("categoryId", params.categoryId);
  }
  if (params.categorySlug) {
    searchParams.set("categorySlug", params.categorySlug);
  }
  if (Array.isArray(params.merchantIds) && params.merchantIds.length > 0) {
    searchParams.set("merchantIds", params.merchantIds.join(","));
  }
  if (params.q && params.q.trim()) {
    searchParams.set("q", params.q.trim());
  }
  if (params.onlyInStock) {
    searchParams.set("onlyInStock", "true");
  }
  if (params.sort) {
    searchParams.set("sort", params.sort);
  }
  if (typeof params.page === "number" && params.page >= 0) {
    searchParams.set("page", String(params.page));
  }
  if (typeof params.size === "number" && params.size > 0) {
    searchParams.set("size", String(params.size));
  }

  const qs = searchParams.toString();
  return apiFetch(`/api/v1/public/catalog/products${qs ? `?${qs}` : ""}`, {
    signal,
  });
}

export function getPublicProduct(productId, signal) {
  return apiFetch(`/api/v1/public/catalog/products/${encodeURIComponent(productId)}`, {
    signal,
  });
}

export function estimateShipping(zipCode, signal) {
  const qs = new URLSearchParams({ zipCode: zipCode || "" }).toString();
  return apiFetch(`/api/v1/public/shipping/estimate?${qs}`, { signal });
}

export function createCheckout(payload) {
  return apiFetch("/api/v1/public/checkout", {
    method: "POST",
    body: payload,
  });
}

export function getPublicOrder(orderNumber, token, signal) {
  const qs = new URLSearchParams({ token: token || "" }).toString();
  return apiFetch(
    `/api/v1/public/orders/${encodeURIComponent(orderNumber)}?${qs}`,
    { signal },
  );
}

export function syncPublicOrderPayment(orderNumber, token, paymentId, signal) {
  const params = new URLSearchParams({ token: token || "" });
  if (paymentId && String(paymentId).trim()) {
    params.set("paymentId", String(paymentId).trim());
  }
  return apiFetch(
    `/api/v1/public/orders/${encodeURIComponent(orderNumber)}/sync-payment?${params.toString()}`,
    { method: "POST", signal },
  );
}

export function simulateDemoPayment(orderNumber, token, outcome = "approved") {
  const qs = new URLSearchParams({
    token: token || "",
    outcome,
  }).toString();
  return apiFetch(
    `/api/v1/public/demo/orders/${encodeURIComponent(orderNumber)}/simulate-payment?${qs}`,
    { method: "POST" },
  );
}
