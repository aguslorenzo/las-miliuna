import { formatArs } from "./formatters";

const AR_TIMEZONE = "America/Argentina/Buenos_Aires";

const arDateFormatter = new Intl.DateTimeFormat("en-CA", {
  timeZone: AR_TIMEZONE,
  year: "numeric",
  month: "2-digit",
  day: "2-digit",
});

const MONTH_NAMES_ES = [
  "Enero",
  "Febrero",
  "Marzo",
  "Abril",
  "Mayo",
  "Junio",
  "Julio",
  "Agosto",
  "Septiembre",
  "Octubre",
  "Noviembre",
  "Diciembre",
];

export function getTodayArIso() {
  return arDateFormatter.format(new Date());
}

export function getStartOfMonthArIso() {
  const today = getTodayArIso();
  return `${today.slice(0, 7)}-01`;
}

export function getCurrentPeriodAr() {
  return getTodayArIso().slice(0, 7);
}

export function formatShortDateAr(isoDate) {
  if (!isoDate || typeof isoDate !== "string") {
    return "";
  }
  const parts = isoDate.split("-");
  if (parts.length !== 3) {
    return isoDate;
  }
  return `${parts[2]}/${parts[1]}`;
}

export function formatDisplayDateAr(isoDate) {
  if (!isoDate || typeof isoDate !== "string") {
    return "";
  }
  const parts = isoDate.split("-");
  if (parts.length !== 3) {
    return isoDate;
  }
  return `${parts[2]}/${parts[1]}/${parts[0]}`;
}

export function formatPeriodLabel(period) {
  if (!period || typeof period !== "string") {
    return "";
  }
  const [year, monthStr] = period.split("-");
  const monthIdx = Number(monthStr) - 1;
  if (!year || !Number.isInteger(monthIdx) || monthIdx < 0 || monthIdx > 11) {
    return period;
  }
  return `${MONTH_NAMES_ES[monthIdx]} ${year}`;
}

export function sanitizePhoneDigits(phone) {
  if (!phone || typeof phone !== "string") {
    return "";
  }
  return phone.replace(/\D/g, "");
}

export function buildFeeReminderWhatsappUrl({
  contactPhone,
  merchantDisplayName,
  billingPeriod,
  expectedAmount,
  dueDate,
}) {
  const digits = sanitizePhoneDigits(contactPhone);
  if (!digits) {
    return null;
  }

  const periodLabel = formatPeriodLabel(billingPeriod);
  const amountLabel = formatArs(expectedAmount);
  const dueLabel = formatDisplayDateAr(dueDate);
  const text = `¡Hola ${merchantDisplayName}! Te recordamos con cariño la cuota mensual de alquiler de espacio en Las Mili y Una correspondiente a ${periodLabel} (${amountLabel}, vencimiento ${dueLabel}). Si ya la abonaste, por favor avisanos así la registramos. ¡Gracias!`;

  return `https://wa.me/${digits}?text=${encodeURIComponent(text)}`;
}

const arDateTimeFormatter = new Intl.DateTimeFormat("es-AR", {
  timeZone: AR_TIMEZONE,
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hour12: false,
});

export function formatDateTimeAr(isoInstant) {
  if (!isoInstant) {
    return "—";
  }
  const date = new Date(isoInstant);
  if (Number.isNaN(date.getTime())) {
    return String(isoInstant);
  }
  return arDateTimeFormatter.format(date);
}

export function arDateStartToIsoInstant(yyyyMmDd) {
  if (!yyyyMmDd || typeof yyyyMmDd !== "string") {
    return undefined;
  }
  const trimmed = yyyyMmDd.trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
    return trimmed;
  }
  return `${trimmed}T00:00:00-03:00`;
}

export function arDateEndToIsoInstant(yyyyMmDd) {
  if (!yyyyMmDd || typeof yyyyMmDd !== "string") {
    return undefined;
  }
  const trimmed = yyyyMmDd.trim();
  if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
    return trimmed;
  }
  return `${trimmed}T23:59:59.999-03:00`;
}

export function buildWhatsappUrl(phone, text = "") {
  const digits = sanitizePhoneDigits(phone);
  if (!digits) {
    return null;
  }
  const query = text ? `?text=${encodeURIComponent(text)}` : "";
  return `https://wa.me/${digits}${query}`;
}

export function generateIdempotencyKey() {
  if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
    return crypto.randomUUID();
  }
  return `idem-${Date.now()}-${Math.random().toString(16).slice(2, 10)}`;
}

export function slugifyFilenamePart(raw, fallback = "archivo") {
  return (
    String(raw || fallback)
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-+|-+$/g, "") || fallback
  );
}
