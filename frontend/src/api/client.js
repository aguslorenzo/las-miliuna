const DEFAULT_API_BASE_URL = "http://localhost:8080";
const AUTH_TOKEN_STORAGE_KEY = "miliuna_admin_token";

const RAW_API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? "").trim();

export const API_BASE_URL = (
  RAW_API_BASE_URL || DEFAULT_API_BASE_URL
).replace(/\/+$/, "");

let unauthorizedHandler = null;

export function getAuthToken() {
  try {
    return window.localStorage.getItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    return null;
  }
}

export function setAuthToken(token) {
  try {
    if (token) {
      window.localStorage.setItem(AUTH_TOKEN_STORAGE_KEY, token);
    } else {
      window.localStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
    }
  } catch {
    // ignore storage errors
  }
}

export function clearAuthToken() {
  try {
    window.localStorage.removeItem(AUTH_TOKEN_STORAGE_KEY);
  } catch {
    // ignore storage errors
  }
}

export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = typeof handler === "function" ? handler : null;
}

function isLoginEndpoint(path) {
  return typeof path === "string" && path.includes("/api/v1/auth/login");
}

export class ApiError extends Error {
  constructor({ status, title, detail, errorCode, errors, rowErrors, raw }) {
    super(detail || title || "Ocurrió un error al comunicarse con el servidor.");
    this.name = "ApiError";
    this.status = status;
    this.title = title || "Error";
    this.detail = detail || title || "Ocurrió un error inesperado.";
    this.errorCode = errorCode || null;
    this.errors = errors || null;
    this.rowErrors = rowErrors || null;
    this.raw = raw || null;
  }
}

function isJsonContentType(contentType) {
  return (
    contentType.includes("application/json") ||
    contentType.includes("application/problem+json")
  );
}

async function parseErrorResponse(response, path) {
  const contentType = response.headers.get("content-type") || "";
  let payload = null;
  if (response.status !== 204 && isJsonContentType(contentType)) {
    try {
      payload = await response.json();
    } catch {
      payload = null;
    }
  }

  if (response.status === 401 && !isLoginEndpoint(path)) {
    clearAuthToken();
    if (unauthorizedHandler) {
      unauthorizedHandler();
    }
  }

  return new ApiError({
    status: payload?.status ?? response.status,
    title: payload?.title || `Error ${response.status}`,
    detail:
      payload?.detail ||
      payload?.message ||
      payload?.title ||
      "No pudimos completar la solicitud. Intentá nuevamente.",
    errorCode: payload?.errorCode || null,
    errors: payload?.errors || null,
    rowErrors: Array.isArray(payload?.rowErrors) ? payload.rowErrors : null,
    raw: payload,
  });
}

export async function apiFetch(path, options = {}) {
  const { method = "GET", body, headers = {}, signal, skipAuth = false } = options;
  const url = path.startsWith("http") ? path : `${API_BASE_URL}${path}`;

  const requestHeaders = {
    Accept: "application/json, application/problem+json",
    ...headers,
  };

  if (!skipAuth && !requestHeaders.Authorization) {
    const token = getAuthToken();
    if (token) {
      requestHeaders.Authorization = `Bearer ${token}`;
    }
  }

  let serializedBody;
  if (body instanceof FormData) {
    serializedBody = body;
  } else if (body !== undefined) {
    requestHeaders["Content-Type"] = "application/json";
    serializedBody = typeof body === "string" ? body : JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(url, {
      method,
      headers: requestHeaders,
      body: serializedBody,
      signal,
    });
  } catch (networkError) {
    if (networkError?.name === "AbortError") {
      throw networkError;
    }
    throw new ApiError({
      status: 0,
      title: "Sin conexión",
      detail: "No pudimos conectarnos con el servidor. Verificá tu conexión e intentá nuevamente.",
      errorCode: "NETWORK_ERROR",
      raw: networkError,
    });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response, path);
  }

  const contentType = response.headers.get("content-type") || "";
  if (response.status === 204 || !isJsonContentType(contentType)) {
    return null;
  }

  try {
    return await response.json();
  } catch {
    return null;
  }
}

export async function apiFetchBlob(path, options = {}) {
  const { method = "GET", headers = {}, signal, skipAuth = false } = options;
  const url = path.startsWith("http") ? path : `${API_BASE_URL}${path}`;

  const requestHeaders = {
    Accept: "text/csv, application/octet-stream, application/problem+json, application/json",
    ...headers,
  };

  if (!skipAuth && !requestHeaders.Authorization) {
    const token = getAuthToken();
    if (token) {
      requestHeaders.Authorization = `Bearer ${token}`;
    }
  }

  let response;
  try {
    response = await fetch(url, {
      method,
      headers: requestHeaders,
      signal,
    });
  } catch (networkError) {
    if (networkError?.name === "AbortError") {
      throw networkError;
    }
    throw new ApiError({
      status: 0,
      title: "Sin conexión",
      detail: "No pudimos conectarnos con el servidor. Verificá tu conexión e intentá nuevamente.",
      errorCode: "NETWORK_ERROR",
      raw: networkError,
    });
  }

  if (!response.ok) {
    throw await parseErrorResponse(response, path);
  }

  const blob = await response.blob();
  return { blob, response };
}
