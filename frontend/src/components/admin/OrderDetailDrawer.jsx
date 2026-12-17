import { useCallback, useEffect, useState } from "react";
import {
  X,
  Loader2,
  AlertCircle,
  MessageCircle,
  MapPin,
  Store,
  Truck,
  CheckCircle2,
  Ban,
  PackageCheck,
  Clock,
  AtSign,
  Mail,
  Phone,
  User,
  RefreshCw,
} from "lucide-react";
import {
  getAdminOrderDetail,
  updateAdminOrderStatus,
  confirmAdminOrderPayment,
  cancelAdminOrder,
  syncAdminOrderPayment,
} from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { buildWhatsappUrl, formatDateTimeAr } from "../../utils/dateAr";
import { ConfirmDialog } from "./ConfirmDialog";

const STATUS_META = {
  PENDING_PAYMENT: {
    label: "Pendiente de pago",
    cls: "bg-neutral-100 text-neutral-600 border-neutral-200",
  },
  RESERVED_IG_LIVE: {
    label: "Reserva IG Live",
    cls: "bg-secondary-purple-100 text-primary-600 border-primary-200",
  },
  PAID: {
    label: "Pagada",
    cls: "bg-accent-green-100 text-accent-green-700 border-accent-green-200",
  },
  PAID_PENDING_DISPATCH: {
    label: "Pendiente despacho",
    cls: "bg-accent-yellow-100 text-accent-yellow-700 border-accent-yellow-300",
  },
  PAID_STOCK_CONFLICT: {
    label: "Conflicto de stock",
    cls: "bg-accent-red-100 text-accent-red-700 border-accent-red-200",
  },
  READY_FOR_PICKUP: {
    label: "Lista para retiro",
    cls: "bg-primary-100 text-primary-600 border-primary-200",
  },
  SHIPPED: {
    label: "Enviada",
    cls: "bg-primary-100 text-primary-600 border-primary-200",
  },
  COMPLETED: {
    label: "Completada",
    cls: "bg-accent-green-100 text-accent-green-700 border-accent-green-200",
  },
  CANCELLED: {
    label: "Cancelada",
    cls: "bg-accent-red-100/70 text-accent-red-600 border-accent-red-200",
  },
  EXPIRED: {
    label: "Expirada",
    cls: "bg-neutral-100 text-neutral-500 border-neutral-200",
  },
};

const CHANNEL_LABELS = {
  WEB: "Tienda Web",
  IN_STORE: "Local / POS",
  ONLINE_IG_LIVE: "Instagram Live",
};

const PAYMENT_LABELS = {
  CASH: "Efectivo",
  CARD: "Tarjeta",
  TRANSFER_QR: "Transferencia / QR",
  MERCADOPAGO: "Mercado Pago",
};

const ADDRESS_LABELS = {
  street: "Calle",
  number: "Altura",
  floor: "Piso",
  apartment: "Depto",
  city: "Ciudad",
  province: "Provincia",
  zipCode: "Código Postal",
  postalCode: "Código Postal",
  notes: "Referencias",
};

function formatShippingAddressEntries(address) {
  if (!address || typeof address !== "object") return [];
  return Object.entries(address)
    .filter(([, value]) => value !== null && value !== undefined && String(value).trim() !== "")
    .map(([key, value]) => ({
      key,
      label: ADDRESS_LABELS[key] || key,
      value: String(value),
    }));
}

export function OrderDetailDrawer({ orderId, onClose, onOrderUpdated }) {
  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");
  const [actionLoading, setActionLoading] = useState(false);

  // Confirm payment form state (RESERVED_IG_LIVE)
  const [showPaymentForm, setShowPaymentForm] = useState(false);
  const [payMethod, setPayMethod] = useState("TRANSFER_QR");
  const [payFulfillment, setPayFulfillment] = useState("STORE_PICKUP");
  const [immediatePickup, setImmediatePickup] = useState(false);

  // ConfirmDialog state (with optional reason/notes input via children)
  const [confirmDialog, setConfirmDialog] = useState({
    open: false,
    title: "",
    description: "",
    confirmLabel: "Confirmar",
    tone: "danger",
    inputLabel: "",
    inputPlaceholder: "",
    actionType: null, // "cancel" | "status"
    targetStatus: null,
  });
  const [dialogInput, setDialogInput] = useState("");

  const loadDetail = useCallback(async () => {
    if (!orderId) return;
    setLoading(true);
    setError("");
    setActionError("");
    try {
      const data = await getAdminOrderDetail(orderId);
      setOrder(data);
    } catch (err) {
      setError(err?.detail || "No pudimos cargar el detalle de la orden.");
    } finally {
      setLoading(false);
    }
  }, [orderId]);

  useEffect(() => {
    if (orderId) {
      setShowPaymentForm(false);
      setPayMethod("TRANSFER_QR");
      setPayFulfillment("STORE_PICKUP");
      setImmediatePickup(false);
      loadDetail();
    } else {
      setOrder(null);
    }
  }, [orderId, loadDetail]);

  useEffect(() => {
    if (!orderId) return undefined;
    const handleEsc = (e) => {
      if (e.key === "Escape" && !confirmDialog.open && !actionLoading) {
        onClose?.();
      }
    };
    window.addEventListener("keydown", handleEsc);
    return () => window.removeEventListener("keydown", handleEsc);
  }, [orderId, confirmDialog.open, actionLoading, onClose]);

  if (!orderId) {
    return null;
  }

  const handleFulfillmentChange = (nextFulfillment) => {
    setPayFulfillment(nextFulfillment);
    if (nextFulfillment === "SHIPPING") {
      setImmediatePickup(false);
    }
  };

  const handleConfirmPaymentSubmit = async (e) => {
    e.preventDefault();
    if (!order || actionLoading) return;
    setActionLoading(true);
    setActionError("");
    try {
      const updated = await confirmAdminOrderPayment(order.id, {
        paymentMethod: payMethod,
        fulfillmentType: payFulfillment,
        immediatePickup: payFulfillment === "STORE_PICKUP" ? immediatePickup : false,
      });
      setOrder(updated);
      setShowPaymentForm(false);
      onOrderUpdated?.(updated);
    } catch (err) {
      setActionError(err?.detail || "No pudimos confirmar el cobro de la reserva.");
    } finally {
      setActionLoading(false);
    }
  };

  const handleDirectStatusTransition = async (targetStatus) => {
    if (!order || actionLoading) return;
    setActionLoading(true);
    setActionError("");
    try {
      const updated = await updateAdminOrderStatus(order.id, { status: targetStatus });
      setOrder(updated);
      onOrderUpdated?.(updated);
    } catch (err) {
      setActionError(err?.detail || "No pudimos actualizar el estado de la orden.");
    } finally {
      setActionLoading(false);
    }
  };

  const handleSyncMercadoPago = async () => {
    if (!order || actionLoading) return;
    setActionLoading(true);
    setActionError("");
    try {
      const updated = await syncAdminOrderPayment(order.id);
      setOrder(updated);
      onOrderUpdated?.(updated);
    } catch (err) {
      setActionError(err?.detail || "No pudimos verificar el pago en Mercado Pago.");
    } finally {
      setActionLoading(false);
    }
  };

  const openCancelDialog = () => {
    if (!order) return;
    const isReservation = order.status === "RESERVED_IG_LIVE";
    setDialogInput("");
    setConfirmDialog({
      open: true,
      title: isReservation ? "Cancelar reserva IG Live" : "Anular orden y revertir saldo",
      description: isReservation
        ? `¿Querés cancelar la reserva #${order.orderNumber}? El stock reservado volverá automáticamente a disponible.`
        : `¿Querés anular la orden #${order.orderNumber}? Se restaurará el stock disponible y se registrará un contra-asiento (SALE_REVERSAL) en cuenta corriente.`,
      confirmLabel: isReservation ? "Cancelar reserva" : "Anular orden",
      tone: "danger",
      inputLabel: "Motivo de cancelación (opcional)",
      inputPlaceholder: "Ej. La clienta desistió de la compra...",
      actionType: "cancel",
      targetStatus: null,
    });
  };

  const openConflictResolutionDialog = (targetStatus) => {
    if (!order) return;
    const isCancel = targetStatus === "CANCELLED";
    setDialogInput("");
    setConfirmDialog({
      open: true,
      title: isCancel
        ? "Cancelar orden con conflicto de stock"
        : "Marcar conflicto como resuelto (Completada)",
      description: isCancel
        ? `La orden #${order.orderNumber} pasará a CANCELLED. Recordá coordinar el reintegro al cliente si ya fue cobrada.`
        : `La orden #${order.orderNumber} pasará a COMPLETED indicando que resolviste el conflicto de stock manualmente.`,
      confirmLabel: isCancel ? "Confirmar cancelación" : "Marcar como Completada",
      tone: isCancel ? "danger" : "warning",
      inputLabel: "Notas de resolución (opcional)",
      inputPlaceholder: "Ej. Se coordinó cambio de modelo por WhatsApp...",
      actionType: "status",
      targetStatus,
    });
  };

  const handleConfirmDialogAction = async () => {
    if (!order || actionLoading) return;
    setActionLoading(true);
    setActionError("");
    try {
      let updated;
      if (confirmDialog.actionType === "cancel") {
        updated = await cancelAdminOrder(order.id, { reason: dialogInput });
      } else if (confirmDialog.actionType === "status" && confirmDialog.targetStatus) {
        updated = await updateAdminOrderStatus(order.id, {
          status: confirmDialog.targetStatus,
          notes: dialogInput,
        });
      }
      if (updated) {
        setOrder(updated);
        onOrderUpdated?.(updated);
      }
      setConfirmDialog((prev) => ({ ...prev, open: false }));
    } catch (err) {
      setActionError(err?.detail || "No pudimos completar la operación solicitada.");
      setConfirmDialog((prev) => ({ ...prev, open: false }));
    } finally {
      setActionLoading(false);
    }
  };

  const statusMeta = order ? STATUS_META[order.status] || STATUS_META.PENDING_PAYMENT : null;
  const whatsappUrl = order?.customerPhone
    ? buildWhatsappUrl(
        order.customerPhone,
        `¡Hola ${order.customerName || order.customerIgHandle || ""}! Te escribimos desde Las Miliuna por tu orden #${order.orderNumber}.`
      )
    : null;
  const addressEntries = formatShippingAddressEntries(order?.shippingAddress);

  const canSyncMercadoPago =
    order &&
    order.paymentMethod === "MERCADOPAGO" &&
    (order.status === "PENDING_PAYMENT" || order.status === "EXPIRED");

  const canCancelOrder =
    order &&
    (order.status === "RESERVED_IG_LIVE" ||
      (order.channel === "IN_STORE" && order.status === "COMPLETED") ||
      (order.channel === "ONLINE_IG_LIVE" && order.status === "PAID_PENDING_DISPATCH"));

  return (
    <div
      className="fixed inset-0 z-50 flex justify-end bg-neutral-700/45 backdrop-blur-[1px]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !confirmDialog.open && !actionLoading) {
          onClose?.();
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="order-drawer-title"
        className="w-full max-w-2xl bg-white h-full shadow-2xl flex flex-col overflow-hidden"
      >
        {/* Header */}
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between gap-3 shrink-0">
          <div className="min-w-0">
            <h2 id="order-drawer-title" className="font-heading text-base sm:text-lg font-bold truncate">
              {order ? `Orden #${order.orderNumber}` : "Detalle de orden"}
            </h2>
            {order && (
              <p className="text-xs text-primary-100">
                {CHANNEL_LABELS[order.channel] || order.channel} · Creada el{" "}
                {formatDateTimeAr(order.createdAt)}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Cerrar detalle de orden"
            className="p-1.5 rounded-lg hover:bg-primary-500 transition-colors cursor-pointer shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Body */}
        <div className="flex-1 overflow-y-auto p-6 space-y-5">
          {loading ? (
            <div className="py-20 flex flex-col items-center justify-center text-neutral-400 gap-2">
              <Loader2 className="w-6 h-6 animate-spin text-primary-400" />
              <span className="text-xs">Cargando detalle...</span>
            </div>
          ) : error ? (
            <div
              role="alert"
              className="p-4 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
            >
              <AlertCircle className="w-4 h-4 shrink-0" />
              <span>{error}</span>
            </div>
          ) : order ? (
            <>
              {/* Status & Overdue banner */}
              <div className="flex flex-wrap items-center justify-between gap-3 p-4 rounded-2xl bg-neutral-50 border border-neutral-100">
                <div className="flex flex-wrap items-center gap-2">
                  <span
                    className={`inline-flex items-center px-3 py-1 rounded-full text-xs font-bold border ${statusMeta.cls}`}
                  >
                    {statusMeta.label}
                  </span>
                  {order.isReservationOverdue && (
                    <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-xs font-bold bg-accent-red-100 text-accent-red-700 border border-accent-red-200">
                      <Clock className="w-3.5 h-3.5" />
                      Reserva vencida
                    </span>
                  )}
                </div>

                <div className="text-right">
                  <span className="text-[11px] text-neutral-400 block">Total</span>
                  <span className="font-heading text-xl font-bold text-neutral-800">
                    {formatArs(order.totalAmount)}
                  </span>
                </div>
              </div>

              {actionError && (
                <div
                  role="alert"
                  className="p-3.5 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs font-medium flex items-start gap-2"
                >
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{actionError}</span>
                </div>
              )}

              {/* Operational Actions Panel */}
              <div className="p-4 rounded-2xl border border-primary-200/70 bg-primary-100/20 space-y-3">
                <h3 className="text-xs font-bold uppercase tracking-wider text-primary-600">
                  Acciones operativas
                </h3>

                {/* RESERVED_IG_LIVE */}
                {order.status === "RESERVED_IG_LIVE" && (
                  <div className="space-y-3">
                    {!showPaymentForm ? (
                      <div className="flex flex-wrap gap-2">
                        <button
                          type="button"
                          disabled={actionLoading}
                          onClick={() => setShowPaymentForm(true)}
                          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
                        >
                          <CheckCircle2 className="w-4 h-4" />
                          Confirmar cobro
                        </button>
                        <button
                          type="button"
                          disabled={actionLoading}
                          onClick={openCancelDialog}
                          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-accent-red-600 bg-white border border-accent-red-200 hover:bg-accent-red-100/60 disabled:opacity-50 cursor-pointer"
                        >
                          <Ban className="w-4 h-4" />
                          Cancelar reserva
                        </button>
                      </div>
                    ) : (
                      <form
                        onSubmit={handleConfirmPaymentSubmit}
                        className="p-3.5 rounded-xl bg-white border border-primary-200 space-y-3"
                      >
                        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                          <div>
                            <label className="block text-xs font-semibold text-neutral-600 mb-1">
                              Método de pago *
                            </label>
                            <select
                              value={payMethod}
                              onChange={(e) => setPayMethod(e.target.value)}
                              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
                            >
                              <option value="TRANSFER_QR">Transferencia / QR</option>
                              <option value="CASH">Efectivo</option>
                              <option value="CARD">Tarjeta</option>
                            </select>
                          </div>

                          <div>
                            <label className="block text-xs font-semibold text-neutral-600 mb-1">
                              Tipo de entrega *
                            </label>
                            <select
                              value={payFulfillment}
                              onChange={(e) => handleFulfillmentChange(e.target.value)}
                              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
                            >
                              <option value="STORE_PICKUP">Retiro en local</option>
                              <option value="SHIPPING">Envío</option>
                            </select>
                          </div>
                        </div>

                        <label
                          className={`flex items-center gap-2 text-xs ${
                            payFulfillment === "SHIPPING"
                              ? "text-neutral-400 cursor-not-allowed"
                              : "text-neutral-700 cursor-pointer"
                          }`}
                        >
                          <input
                            type="checkbox"
                            checked={payFulfillment === "STORE_PICKUP" && immediatePickup}
                            disabled={payFulfillment === "SHIPPING"}
                            onChange={(e) => setImmediatePickup(e.target.checked)}
                            className="accent-primary-400 rounded"
                          />
                          <span>
                            Retira en este momento (pasa directo a <strong>Completada</strong>)
                          </span>
                        </label>

                        <div className="flex items-center justify-end gap-2 pt-1">
                          <button
                            type="button"
                            disabled={actionLoading}
                            onClick={() => setShowPaymentForm(false)}
                            className="px-3 py-1.5 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
                          >
                            Volver
                          </button>
                          <button
                            type="submit"
                            disabled={actionLoading}
                            className="inline-flex items-center gap-1.5 px-4 py-1.5 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
                          >
                            {actionLoading && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
                            Confirmar pago y acreditar
                          </button>
                        </div>
                      </form>
                    )}
                  </div>
                )}

                {/* PAID_PENDING_DISPATCH */}
                {order.status === "PAID_PENDING_DISPATCH" && (
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={() => handleDirectStatusTransition("READY_FOR_PICKUP")}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-primary-600 bg-white border border-primary-300 hover:bg-primary-100/50 disabled:opacity-50 cursor-pointer"
                    >
                      <Store className="w-3.5 h-3.5" />
                      Lista para retiro
                    </button>
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={() => handleDirectStatusTransition("SHIPPED")}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-primary-600 bg-white border border-primary-300 hover:bg-primary-100/50 disabled:opacity-50 cursor-pointer"
                    >
                      <Truck className="w-3.5 h-3.5" />
                      Marcar Enviada
                    </button>
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={() => handleDirectStatusTransition("COMPLETED")}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
                    >
                      <PackageCheck className="w-3.5 h-3.5" />
                      Marcar Completada
                    </button>
                    {canCancelOrder && (
                      <button
                        type="button"
                        disabled={actionLoading}
                        onClick={openCancelDialog}
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-accent-red-600 bg-white border border-accent-red-200 hover:bg-accent-red-100/60 disabled:opacity-50 cursor-pointer"
                      >
                        <Ban className="w-3.5 h-3.5" />
                        Anular venta IG Live
                      </button>
                    )}
                  </div>
                )}

                {/* READY_FOR_PICKUP / SHIPPED */}
                {(order.status === "READY_FOR_PICKUP" || order.status === "SHIPPED") && (
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={() => handleDirectStatusTransition("COMPLETED")}
                      className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
                    >
                      {actionLoading ? (
                        <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      ) : (
                        <PackageCheck className="w-4 h-4" />
                      )}
                      Marcar como Entregada / Completada
                    </button>
                  </div>
                )}

                {/* PAID_STOCK_CONFLICT */}
                {order.status === "PAID_STOCK_CONFLICT" && (
                  <div className="space-y-2">
                    <p className="text-xs text-accent-red-700">
                      Esta orden tuvo un conflicto de stock tras el pago. Coordiná con el cliente y elegí cómo cerrarla:
                    </p>
                    <div className="flex flex-wrap gap-2">
                      <button
                        type="button"
                        disabled={actionLoading}
                        onClick={() => openConflictResolutionDialog("COMPLETED")}
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
                      >
                        <CheckCircle2 className="w-4 h-4" />
                        Resolver como Completada
                      </button>
                      <button
                        type="button"
                        disabled={actionLoading}
                        onClick={() => openConflictResolutionDialog("CANCELLED")}
                        className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-accent-red-500 hover:bg-accent-red-600 disabled:opacity-50 cursor-pointer"
                      >
                        <Ban className="w-4 h-4" />
                        Cancelar orden
                      </button>
                    </div>
                  </div>
                )}

                {/* IN_STORE + COMPLETED */}
                {order.channel === "IN_STORE" && order.status === "COMPLETED" && (
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={openCancelDialog}
                      className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-accent-red-600 bg-white border border-accent-red-200 hover:bg-accent-red-100/60 disabled:opacity-50 cursor-pointer"
                    >
                      <Ban className="w-4 h-4" />
                      Anular venta presencial (devolver stock + contra-asiento)
                    </button>
                  </div>
                )}

                {/* MERCADOPAGO active sync (PENDING_PAYMENT / EXPIRED) */}
                {canSyncMercadoPago && (
                  <div className="flex flex-wrap gap-2">
                    <button
                      type="button"
                      disabled={actionLoading}
                      onClick={handleSyncMercadoPago}
                      className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-500 hover:bg-primary-600 disabled:opacity-50 cursor-pointer"
                    >
                      <RefreshCw className={`w-3.5 h-3.5 ${actionLoading ? "animate-spin" : ""}`} />
                      Verificar pago en Mercado Pago
                    </button>
                  </div>
                )}

                {/* No actions available */}
                {!(
                  canSyncMercadoPago ||
                  order.status === "RESERVED_IG_LIVE" ||
                  order.status === "PAID_PENDING_DISPATCH" ||
                  order.status === "READY_FOR_PICKUP" ||
                  order.status === "SHIPPED" ||
                  order.status === "PAID_STOCK_CONFLICT" ||
                  (order.channel === "IN_STORE" && order.status === "COMPLETED")
                ) && (
                  <p className="text-xs text-neutral-500">
                    No hay transiciones operativas pendientes para esta orden en estado{" "}
                    <strong>{statusMeta.label}</strong>.
                  </p>
                )}
              </div>

              {/* Customer & Delivery grid */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div className="p-4 rounded-2xl border border-neutral-100 bg-white space-y-2">
                  <h3 className="text-xs font-bold uppercase tracking-wider text-neutral-400">
                    Clienta
                  </h3>
                  <div className="space-y-1.5 text-xs text-neutral-700">
                    <p className="flex items-center gap-2">
                      <User className="w-3.5 h-3.5 text-neutral-400 shrink-0" />
                      <span>{order.customerName || "Consumidor final"}</span>
                    </p>
                    {order.customerIgHandle && (
                      <p className="flex items-center gap-2">
                        <AtSign className="w-3.5 h-3.5 text-primary-400 shrink-0" />
                        <span className="font-semibold text-primary-600">
                          {order.customerIgHandle}
                        </span>
                      </p>
                    )}
                    {order.customerPhone && (
                      <p className="flex items-center gap-2">
                        <Phone className="w-3.5 h-3.5 text-neutral-400 shrink-0" />
                        <span>{order.customerPhone}</span>
                      </p>
                    )}
                    {order.customerEmail && (
                      <p className="flex items-center gap-2">
                        <Mail className="w-3.5 h-3.5 text-neutral-400 shrink-0" />
                        <span className="truncate">{order.customerEmail}</span>
                      </p>
                    )}
                  </div>

                  {whatsappUrl && (
                    <a
                      href={whatsappUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="mt-2 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 transition-colors"
                    >
                      <MessageCircle className="w-3.5 h-3.5" />
                      Escribir por WhatsApp
                    </a>
                  )}
                </div>

                <div className="p-4 rounded-2xl border border-neutral-100 bg-white space-y-2">
                  <h3 className="text-xs font-bold uppercase tracking-wider text-neutral-400">
                    Pago y Entrega
                  </h3>
                  <div className="space-y-1.5 text-xs text-neutral-700">
                    <p>
                      Método de pago:{" "}
                      <strong>
                        {order.paymentMethod
                          ? PAYMENT_LABELS[order.paymentMethod] || order.paymentMethod
                          : "Pendiente"}
                      </strong>
                    </p>
                    <p>
                      Entrega:{" "}
                      <strong>
                        {order.fulfillmentType === "SHIPPING"
                          ? "Envío a domicilio"
                          : "Retiro en local"}
                      </strong>
                    </p>
                    {order.paidAt && (
                      <p>
                        Pagada el: <strong>{formatDateTimeAr(order.paidAt)}</strong>
                      </p>
                    )}
                    {order.reservationExpiresAt && (
                      <p>
                        Vencimiento reserva:{" "}
                        <strong className={order.isReservationOverdue ? "text-accent-red-600" : ""}>
                          {formatDateTimeAr(order.reservationExpiresAt)}
                        </strong>
                      </p>
                    )}
                    {order.paymentMethod === "MERCADOPAGO" && (
                      <div className="pt-2 mt-2 border-t border-neutral-100 space-y-1 text-[11px] text-neutral-600">
                        <p className="font-bold text-neutral-500 uppercase tracking-wider text-[10px]">
                          Auditoría Mercado Pago
                        </p>
                        {order.mpPaymentId && (
                          <p>
                            ID de pago:{" "}
                            <strong className="font-mono text-neutral-800">{order.mpPaymentId}</strong>
                          </p>
                        )}
                        {order.mpPreferenceId && (
                          <p>
                            Preferencia:{" "}
                            <strong className="font-mono text-neutral-700 break-all">{order.mpPreferenceId}</strong>
                          </p>
                        )}
                        {order.mpPaymentStatus && (
                          <p>
                            Estado MP:{" "}
                            <strong>
                              {order.mpPaymentStatus}
                              {order.mpPaymentStatusDetail ? ` (${order.mpPaymentStatusDetail})` : ""}
                            </strong>
                          </p>
                        )}
                        {(order.mpPaymentMethodId || order.mpPaymentTypeId) && (
                          <p>
                            Medio MP:{" "}
                            <strong>
                              {[order.mpPaymentMethodId, order.mpPaymentTypeId].filter(Boolean).join(" · ")}
                            </strong>
                          </p>
                        )}
                      </div>
                    )}
                  </div>
                </div>
              </div>

              {/* Shipping Address */}
              {order.fulfillmentType === "SHIPPING" && addressEntries.length > 0 && (
                <div className="p-4 rounded-2xl border border-neutral-100 bg-neutral-50/70 space-y-2">
                  <h3 className="text-xs font-bold uppercase tracking-wider text-neutral-500 flex items-center gap-1.5">
                    <MapPin className="w-3.5 h-3.5 text-primary-500" />
                    Dirección de envío
                  </h3>
                  <div className="grid grid-cols-2 gap-x-4 gap-y-1.5 text-xs">
                    {addressEntries.map((entry) => (
                      <div key={entry.key}>
                        <span className="text-neutral-400">{entry.label}: </span>
                        <span className="font-semibold text-neutral-700">{entry.value}</span>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              {/* Items table */}
              <div className="space-y-2">
                <h3 className="text-xs font-bold uppercase tracking-wider text-neutral-400">
                  Productos ({order.items?.length || 0})
                </h3>
                <div className="border border-neutral-100 rounded-2xl overflow-hidden">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-neutral-50 text-neutral-500 border-b border-neutral-100">
                      <tr>
                        <th className="px-3.5 py-2.5 font-bold">Producto</th>
                        <th className="px-3 py-2.5 font-bold text-center">Cant.</th>
                        <th className="px-3 py-2.5 font-bold text-right">P. Unit.</th>
                        <th className="px-3.5 py-2.5 font-bold text-right">Subtotal</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-neutral-100">
                      {(order.items || []).map((item) => (
                        <tr key={item.id}>
                          <td className="px-3.5 py-2.5">
                            <p className="font-semibold text-neutral-700">{item.productName}</p>
                            <p className="text-[11px] font-mono text-neutral-400">{item.sku}</p>
                          </td>
                          <td className="px-3 py-2.5 text-center font-semibold text-neutral-700">
                            {item.quantity}
                          </td>
                          <td className="px-3 py-2.5 text-right text-neutral-600">
                            {formatArs(item.unitPrice)}
                          </td>
                          <td className="px-3.5 py-2.5 text-right font-bold text-neutral-800">
                            {formatArs(item.subtotalAmount)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {/* Totals breakdown */}
                <div className="p-3.5 rounded-xl bg-neutral-50 border border-neutral-100 space-y-1 text-xs">
                  <div className="flex justify-between text-neutral-500">
                    <span>Subtotal productos</span>
                    <span>{formatArs(order.subtotalAmount)}</span>
                  </div>
                  {Number(order.shippingAmount) > 0 && (
                    <div className="flex justify-between text-neutral-500">
                      <span>Envío estimado</span>
                      <span>{formatArs(order.shippingAmount)}</span>
                    </div>
                  )}
                  {Number(order.discountAmount) > 0 && (
                    <div className="flex justify-between text-accent-green-700">
                      <span>Descuento</span>
                      <span>-{formatArs(order.discountAmount)}</span>
                    </div>
                  )}
                  <div className="flex justify-between font-bold text-sm text-neutral-800 pt-1.5 border-t border-neutral-200/70">
                    <span>Total</span>
                    <span>{formatArs(order.totalAmount)}</span>
                  </div>
                </div>
              </div>

              {/* Notes */}
              {order.notes && (
                <div className="p-3.5 rounded-xl bg-secondary-purple-100/40 border border-neutral-200/70 space-y-1">
                  <span className="text-[11px] font-bold uppercase tracking-wider text-neutral-500 block">
                    Notas e historial
                  </span>
                  <p className="text-xs text-neutral-700 whitespace-pre-wrap leading-relaxed">
                    {order.notes}
                  </p>
                </div>
              )}
            </>
          ) : null}
        </div>
      </div>

      <ConfirmDialog
        open={confirmDialog.open}
        title={confirmDialog.title}
        description={confirmDialog.description}
        confirmLabel={confirmDialog.confirmLabel}
        tone={confirmDialog.tone}
        loading={actionLoading}
        onConfirm={handleConfirmDialogAction}
        onCancel={() => setConfirmDialog((prev) => ({ ...prev, open: false }))}
      >
        {confirmDialog.inputLabel && (
          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              {confirmDialog.inputLabel}
            </label>
            <textarea
              rows={3}
              value={dialogInput}
              onChange={(e) => setDialogInput(e.target.value)}
              maxLength={500}
              placeholder={confirmDialog.inputPlaceholder}
              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 resize-none"
            />
          </div>
        )}
      </ConfirmDialog>
    </div>
  );
}
