import { apiFetch, apiFetchBlob } from "./client";
import { arDateEndToIsoInstant, arDateStartToIsoInstant } from "../utils/dateAr";

function buildQuery(params = {}) {
  const sp = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value).trim() !== "") {
      sp.set(key, String(value));
    }
  });
  const qs = sp.toString();
  return qs ? `?${qs}` : "";
}

export function loginAdmin({ email, password }) {
  return apiFetch("/api/v1/auth/login", {
    method: "POST",
    body: { email, password },
    skipAuth: true,
  });
}

export function getCurrentAdmin(options) {
  return apiFetch("/api/v1/auth/me", options);
}

export function updateOperationalMode(operationalMode) {
  return apiFetch("/api/v1/admin/store/operational-mode", {
    method: "PATCH",
    body: { operationalMode },
  });
}

export function getDashboardSummary({ from, to } = {}, options) {
  return apiFetch(`/api/v1/admin/dashboard/summary${buildQuery({ from, to })}`, options);
}

export function getDashboardRankings({ from, to, limit = 10 } = {}, options) {
  return apiFetch(
    `/api/v1/admin/dashboard/rankings${buildQuery({ from, to, limit })}`,
    options
  );
}

export function getAdminFees(period, options) {
  return apiFetch(`/api/v1/admin/fees${buildQuery({ period })}`, options);
}

export function payMerchantFee(merchantId, { billingPeriod, amount, paymentMethod, notes }) {
  return apiFetch(`/api/v1/admin/merchants/${merchantId}/fees/pay`, {
    method: "POST",
    body: {
      billingPeriod,
      amount,
      paymentMethod,
      notes: notes && notes.trim() ? notes.trim() : null,
    },
  });
}

/* ==================== ADMIN PRODUCTS ==================== */

export function listAdminProducts(
  { merchantId, categoryId, isActive, stockSemaphore, imageStatus, q, page = 0, size = 20, sort } = {},
  options
) {
  return apiFetch(
    `/api/v1/admin/products${buildQuery({
      merchantId,
      categoryId,
      isActive,
      stockSemaphore,
      imageStatus,
      q,
      page,
      size,
      sort,
    })}`,
    options
  );
}

export function createAdminProduct(payload) {
  return apiFetch("/api/v1/admin/products", {
    method: "POST",
    body: payload,
  });
}

export function updateAdminProduct(productId, payload) {
  return apiFetch(`/api/v1/admin/products/${productId}`, {
    method: "PATCH",
    body: payload,
  });
}

export function batchUpdateAdminProducts(items) {
  return apiFetch("/api/v1/admin/products/batch", {
    method: "PATCH",
    body: { items },
  });
}

export function deactivateAdminProduct(productId) {
  return apiFetch(`/api/v1/admin/products/${productId}`, {
    method: "DELETE",
  });
}

/* ==================== ADMIN CATEGORIES ==================== */

export function listAdminCategories(options) {
  return apiFetch("/api/v1/admin/categories", options);
}

export function createAdminCategory(payload) {
  return apiFetch("/api/v1/admin/categories", {
    method: "POST",
    body: payload,
  });
}

export function updateAdminCategory(categoryId, payload) {
  return apiFetch(`/api/v1/admin/categories/${categoryId}`, {
    method: "PATCH",
    body: payload,
  });
}

export function deactivateAdminCategory(categoryId) {
  return apiFetch(`/api/v1/admin/categories/${categoryId}`, {
    method: "DELETE",
  });
}

/* ==================== ADMIN MERCHANT CSV ==================== */

export function exportMerchantCatalogCsv(merchantId, options) {
  return apiFetchBlob(`/api/v1/admin/merchants/${merchantId}/catalog/csv`, options);
}

export function importMerchantCatalogCsv(merchantId, file, overwriteMode = false) {
  const formData = new FormData();
  formData.append("file", file);
  return apiFetch(
    `/api/v1/admin/merchants/${merchantId}/catalog/csv${buildQuery({ overwriteMode })}`,
    {
      method: "POST",
      body: formData,
    }
  );
}

/* ==================== ADMIN MERCHANTS ==================== */

export function listAdminMerchants(options) {
  return apiFetch("/api/v1/admin/merchants", options);
}

export function createAdminMerchant(payload) {
  return apiFetch("/api/v1/admin/merchants", {
    method: "POST",
    body: payload,
  });
}

export function updateAdminMerchant(merchantId, payload) {
  return apiFetch(`/api/v1/admin/merchants/${merchantId}`, {
    method: "PATCH",
    body: payload,
  });
}

/* ==================== ADMIN POS ==================== */

export function searchPosProducts(
  { sku, q, merchantId, page = 0, size = 20, sort } = {},
  options
) {
  return apiFetch(
    `/api/v1/admin/pos/products${buildQuery({
      sku,
      q,
      merchantId,
      page,
      size,
      sort,
    })}`,
    options
  );
}

export function createPosSale(payload) {
  return apiFetch("/api/v1/admin/pos/sales", {
    method: "POST",
    body: payload,
  });
}

export function createPosReservation(payload) {
  return apiFetch("/api/v1/admin/pos/reservations", {
    method: "POST",
    body: payload,
  });
}

/* ==================== ADMIN ORDERS ==================== */

export function listAdminOrders(
  { channel, status, q, from, to, page = 0, size = 20, sort } = {},
  options
) {
  return apiFetch(
    `/api/v1/admin/orders${buildQuery({
      channel,
      status,
      q,
      from: arDateStartToIsoInstant(from),
      to: arDateEndToIsoInstant(to),
      page,
      size,
      sort,
    })}`,
    options
  );
}

export function getAdminOrderDetail(orderId, options) {
  return apiFetch(`/api/v1/admin/orders/${orderId}`, options);
}

export function syncAdminOrderPayment(orderId) {
  return apiFetch(`/api/v1/admin/orders/${orderId}/sync-payment`, {
    method: "POST",
  });
}

export function updateAdminOrderStatus(orderId, { status, notes } = {}) {
  return apiFetch(`/api/v1/admin/orders/${orderId}/status`, {
    method: "PATCH",
    body: {
      status,
      notes: notes && notes.trim() ? notes.trim() : null,
    },
  });
}

export function confirmAdminOrderPayment(
  orderId,
  { paymentMethod, fulfillmentType, immediatePickup }
) {
  return apiFetch(`/api/v1/admin/orders/${orderId}/confirm-payment`, {
    method: "POST",
    body: {
      paymentMethod,
      fulfillmentType,
      immediatePickup: fulfillmentType === "STORE_PICKUP" ? Boolean(immediatePickup) : false,
    },
  });
}

export function cancelAdminOrder(orderId, { reason } = {}) {
  return apiFetch(`/api/v1/admin/orders/${orderId}/cancel`, {
    method: "POST",
    body: {
      reason: reason && reason.trim() ? reason.trim() : null,
    },
  });
}

/* ==================== ADMIN LEDGER ==================== */

export function getLedgerBalances(options) {
  return apiFetch("/api/v1/admin/ledger/balances", options);
}

export function getMerchantLedger(
  merchantId,
  { entryType, from, to, page = 0, size = 20, sort } = {},
  options
) {
  return apiFetch(
    `/api/v1/admin/merchants/${merchantId}/ledger${buildQuery({
      entryType,
      from,
      to,
      page,
      size,
      sort,
    })}`,
    options
  );
}

export function registerMerchantPayout(
  merchantId,
  { amount, notes, idempotencyKey }
) {
  return apiFetch(`/api/v1/admin/merchants/${merchantId}/ledger/payouts`, {
    method: "POST",
    body: {
      amount,
      notes: notes && notes.trim() ? notes.trim() : null,
      idempotencyKey: idempotencyKey || null,
    },
  });
}

export function registerMerchantAdjustment(
  merchantId,
  { amount, reason, idempotencyKey }
) {
  return apiFetch(`/api/v1/admin/merchants/${merchantId}/ledger/adjustments`, {
    method: "POST",
    body: {
      amount,
      reason: reason ? reason.trim() : "",
      idempotencyKey: idempotencyKey || null,
    },
  });
}

export function exportMerchantLedgerCsv(merchantId, { from, to } = {}, options) {
  return apiFetchBlob(
    `/api/v1/admin/merchants/${merchantId}/ledger/export${buildQuery({ from, to })}`,
    options
  );
}

/* ==================== ADMIN MEDIA (CLOUDINARY) ==================== */

export function requestMediaUploadSignature(target) {
  return apiFetch("/api/v1/admin/media/upload-signature", {
    method: "POST",
    body: { target },
  });
}

/* ==================== ADMIN SHIPPING ZONES ==================== */

export function listAdminShippingZones(options) {
  return apiFetch("/api/v1/admin/shipping-zones", options);
}

export function createAdminShippingZone(payload) {
  return apiFetch("/api/v1/admin/shipping-zones", {
    method: "POST",
    body: payload,
  });
}

export function updateAdminShippingZone(zoneId, payload) {
  return apiFetch(`/api/v1/admin/shipping-zones/${zoneId}`, {
    method: "PATCH",
    body: payload,
  });
}

export function deactivateAdminShippingZone(zoneId) {
  return apiFetch(`/api/v1/admin/shipping-zones/${zoneId}`, {
    method: "DELETE",
  });
}
