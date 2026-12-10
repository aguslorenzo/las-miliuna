import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import {
  AlertTriangle,
  CheckCircle2,
  Clock,
  FlaskConical,
  Loader2,
  MessageCircle,
  RefreshCw,
  ShoppingBag,
  XCircle,
} from "lucide-react";
import { TopBanner } from "../components/TopBanner";
import { Navbar } from "../components/Navbar";
import { Footer } from "../components/Footer";
import { getPublicOrder, simulateDemoPayment } from "../api/publicApi";
import { formatArs } from "../utils/formatters";

const STATUS_META = {
  PENDING_PAYMENT: {
    icon: Clock,
    badge: "bg-amber-100 text-amber-800 border-amber-200",
    title: "Pago pendiente de confirmación",
    description:
      "Tu reserva está activa. Apenas MercadoPago confirme el pago vas a ver tu pedido actualizado acá.",
  },
  PAID_PENDING_DISPATCH: {
    icon: CheckCircle2,
    badge: "bg-emerald-100 text-emerald-800 border-emerald-200",
    title: "¡Pago confirmado!",
    description:
      "Recibimos tu pago correctamente. Escribile a Mili por WhatsApp para coordinar la entrega o el retiro.",
  },
  PAID: {
    icon: CheckCircle2,
    badge: "bg-emerald-100 text-emerald-800 border-emerald-200",
    title: "¡Pago confirmado!",
    description:
      "Recibimos tu pago correctamente. Escribile a Mili por WhatsApp para coordinar tu pedido.",
  },
  READY_FOR_PICKUP: {
    icon: CheckCircle2,
    badge: "bg-emerald-100 text-emerald-800 border-emerald-200",
    title: "Listo para retirar",
    description: "Tu pedido ya está preparado para retirar por el local.",
  },
  SHIPPED: {
    icon: CheckCircle2,
    badge: "bg-emerald-100 text-emerald-800 border-emerald-200",
    title: "Pedido despachado",
    description: "Tu pedido ya fue despachado.",
  },
  COMPLETED: {
    icon: CheckCircle2,
    badge: "bg-emerald-100 text-emerald-800 border-emerald-200",
    title: "Pedido completado",
    description: "¡Gracias por elegir a nuestros emprendedores locales!",
  },
  PAID_STOCK_CONFLICT: {
    icon: AlertTriangle,
    badge: "bg-orange-100 text-orange-800 border-orange-200",
    title: "Pago recibido — requiere coordinación",
    description:
      "Tu pago ingresó luego del vencimiento de la reserva y uno de los productos se quedó sin stock. Escribile a Mili por WhatsApp para coordinar cambio o devolución inmediata.",
  },
  CANCELLED: {
    icon: XCircle,
    badge: "bg-red-100 text-red-800 border-red-200",
    title: "Pedido cancelado",
    description:
      "El pago no pudo completarse o el pedido fue cancelado. El stock reservado ya fue liberado.",
  },
  EXPIRED: {
    icon: XCircle,
    badge: "bg-neutral-200 text-neutral-700 border-neutral-300",
    title: "Reserva vencida",
    description:
      "Pasó el tiempo límite para completar el pago y la reserva expiró. Podés volver al catálogo e intentarlo nuevamente.",
  },
};

const MAX_POLL_ATTEMPTS = 10;

export function CheckoutReturn() {
  const [searchParams] = useSearchParams();
  const orderNumber = searchParams.get("orderNumber") || "";
  const token = searchParams.get("token") || "";
  const isDemoParam = searchParams.get("demo") === "true";

  const [order, setOrder] = useState(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);
  const [simulating, setSimulating] = useState(false);
  const [demoMessage, setDemoMessage] = useState("");
  const pollCountRef = useRef(0);

  const fetchOrder = useCallback(
    async ({ silent = false } = {}) => {
      if (!orderNumber || !token) {
        setError("Faltan datos de seguimiento (orderNumber o token) en el enlace.");
        setLoading(false);
        return;
      }
      if (!silent) {
        setRefreshing(true);
      }
      try {
        const data = await getPublicOrder(orderNumber, token);
        setOrder(data);
        setError(null);
      } catch (err) {
        setError(
          err.detail || "No pudimos encontrar el pedido solicitado.",
        );
      } finally {
        setLoading(false);
        setRefreshing(false);
      }
    },
    [orderNumber, token],
  );

  useEffect(() => {
    pollCountRef.current = 0;
    setLoading(true);
    fetchOrder({ silent: true });
  }, [fetchOrder]);

  // Bounded polling while PENDING_PAYMENT in non-demo mode
  useEffect(() => {
    if (
      !order ||
      order.status !== "PENDING_PAYMENT" ||
      isDemoParam ||
      pollCountRef.current >= MAX_POLL_ATTEMPTS
    ) {
      return undefined;
    }

    const timer = setTimeout(() => {
      pollCountRef.current += 1;
      fetchOrder({ silent: true });
    }, 4000);

    return () => clearTimeout(timer);
  }, [order, isDemoParam, fetchOrder]);

  const handleSimulateDemo = async (outcome) => {
    if (simulating) return;
    setSimulating(true);
    setDemoMessage("");
    try {
      const updated = await simulateDemoPayment(orderNumber, token, outcome);
      setOrder(updated);
      setDemoMessage(
        outcome === "approved"
          ? "Pago demo aprobado correctamente."
          : "Pago demo rechazado y stock liberado.",
      );
    } catch (err) {
      setDemoMessage(
        err.detail || "No pudimos simular el pago en modo demo.",
      );
    } finally {
      setSimulating(false);
    }
  };

  const statusInfo = order
    ? STATUS_META[order.status] || {
        icon: Clock,
        badge: "bg-neutral-100 text-neutral-700 border-neutral-200",
        title: `Estado: ${order.status}`,
        description: "Consultá con Las Miliuna para más información.",
      }
    : null;
  const StatusIcon = statusInfo?.icon || Clock;

  return (
    <div className="min-h-screen flex flex-col bg-neutral-100/30 font-sans text-neutral-600">
      <TopBanner />
      <Navbar />

      <main className="flex-1 w-full max-w-3xl mx-auto px-4 sm:px-6 py-10">
        {loading && (
          <div className="bg-white rounded-3xl border border-neutral-100 shadow-sm p-10 text-center space-y-3">
            <Loader2 className="w-8 h-8 text-primary-400 animate-spin mx-auto" />
            <p className="font-heading text-sm font-bold text-neutral-600">
              Consultando el estado de tu pedido...
            </p>
          </div>
        )}

        {!loading && error && (
          <div className="bg-white rounded-3xl border border-red-100 shadow-sm p-8 text-center space-y-4">
            <XCircle className="w-10 h-10 text-red-400 mx-auto" />
            <h1 className="font-heading text-xl font-bold text-neutral-700">
              No pudimos cargar tu pedido
            </h1>
            <p className="text-xs sm:text-sm text-neutral-500 max-w-md mx-auto">
              {error}
            </p>
            <div className="pt-2">
              <Link
                to="/catalogo"
                className="font-heading inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-primary-400 hover:bg-primary-500 text-white text-xs font-bold"
              >
                <ShoppingBag className="w-4 h-4" />
                Volver al catálogo
              </Link>
            </div>
          </div>
        )}

        {!loading && !error && order && (
          <div className="space-y-6">
            {/* Tarjeta de estado */}
            <section className="bg-white rounded-3xl border border-neutral-100 shadow-sm p-6 sm:p-8 space-y-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <span
                  className={`inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold border ${statusInfo.badge}`}
                >
                  <StatusIcon className="w-3.5 h-3.5" />
                  {statusInfo.title}
                </span>

                <span className="text-xs font-semibold text-neutral-400">
                  Pedido #{order.orderNumber}
                </span>
              </div>

              <p className="text-xs sm:text-sm text-neutral-500 leading-relaxed">
                {statusInfo.description}
              </p>

              {/* Acciones principales */}
              <div className="flex flex-wrap items-center gap-3 pt-2">
                {order.whatsappUrl && (
                  <a
                    href={order.whatsappUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="font-heading inline-flex items-center justify-center gap-2 px-5 py-3 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold shadow-sm transition-colors"
                  >
                    <MessageCircle className="w-4 h-4" />
                    Coordinar por WhatsApp con Mili
                  </a>
                )}

                {order.status === "PENDING_PAYMENT" && (
                  <button
                    type="button"
                    disabled={refreshing}
                    onClick={() => fetchOrder()}
                    className="inline-flex items-center gap-1.5 px-4 py-3 rounded-xl bg-neutral-100 hover:bg-neutral-200 text-neutral-600 text-xs font-semibold cursor-pointer disabled:opacity-50"
                  >
                    <RefreshCw
                      className={`w-3.5 h-3.5 ${refreshing ? "animate-spin" : ""}`}
                    />
                    Actualizar estado
                  </button>
                )}

                <Link
                  to="/catalogo"
                  className="inline-flex items-center gap-1.5 px-4 py-3 rounded-xl border border-neutral-200 hover:border-primary-300 text-neutral-600 text-xs font-semibold"
                >
                  Seguir explorando
                </Link>
              </div>
            </section>

            {/* Recuadro discreto de Modo Demo */}
            {isDemoParam && order.status === "PENDING_PAYMENT" && (
              <section className="bg-secondary-purple-100/60 border border-primary-200 rounded-2xl p-5 space-y-3">
                <div className="flex items-center gap-2 text-xs font-bold text-primary-700">
                  <FlaskConical className="w-4 h-4" />
                  Modo Demo — Simulador de Pago
                </div>
                <p className="text-xs text-neutral-600">
                  Estás probando el checkout sin pasar una tarjeta real. Elegí
                  cómo querés resolver este pago en vivo:
                </p>
                <div className="flex flex-wrap gap-2.5">
                  <button
                    type="button"
                    disabled={simulating}
                    onClick={() => handleSimulateDemo("approved")}
                    className="px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold cursor-pointer disabled:opacity-50 inline-flex items-center gap-1.5"
                  >
                    {simulating && (
                      <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    )}
                    Simular pago aprobado
                  </button>
                  <button
                    type="button"
                    disabled={simulating}
                    onClick={() => handleSimulateDemo("rejected")}
                    className="px-4 py-2 rounded-xl bg-white border border-red-200 hover:bg-red-50 text-red-700 text-xs font-bold cursor-pointer disabled:opacity-50"
                  >
                    Simular pago rechazado
                  </button>
                </div>
                {demoMessage && (
                  <p className="text-xs font-medium text-neutral-600">
                    {demoMessage}
                  </p>
                )}
              </section>
            )}

            {/* Resumen del pedido */}
            <section className="bg-white rounded-3xl border border-neutral-100 shadow-sm p-6 sm:p-8 space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-2 pb-4 border-b border-neutral-100">
                <h2 className="font-heading text-base font-bold text-neutral-700">
                  Resumen del pedido
                </h2>
                <span className="text-xs text-neutral-500">
                  {order.deliverySummary}
                </span>
              </div>

              <div className="divide-y divide-neutral-100">
                {(order.items || []).map((item) => (
                  <div
                    key={`${item.productId}-${item.sku}`}
                    className="py-3 flex items-center justify-between gap-4 text-xs"
                  >
                    <div>
                      <p className="font-bold text-neutral-700">
                        {item.productName}
                      </p>
                      <p className="text-[11px] text-neutral-400">
                        {item.quantity} × {formatArs(item.unitPrice)}
                      </p>
                    </div>
                    <span className="font-bold text-neutral-700">
                      {formatArs(item.subtotalAmount)}
                    </span>
                  </div>
                ))}
              </div>

              <div className="pt-4 border-t border-neutral-100 space-y-2 text-xs">
                <div className="flex justify-between text-neutral-500">
                  <span>Subtotal productos</span>
                  <span>{formatArs(order.subtotalAmount)}</span>
                </div>
                {order.fulfillmentType === "SHIPPING" && (
                  <div className="flex justify-between text-neutral-400">
                    <span>Envío estimado (se coordina aparte por WhatsApp)</span>
                    <span>
                      {Number(order.shippingEstimateAmount) > 0
                        ? formatArs(order.shippingEstimateAmount)
                        : "A coordinar"}
                    </span>
                  </div>
                )}
                <div className="flex justify-between text-sm font-bold text-neutral-700 pt-2 border-t border-neutral-100">
                  <span>Total abonado en MercadoPago</span>
                  <span className="font-heading text-primary-500 text-base">
                    {formatArs(order.totalAmount)}
                  </span>
                </div>
                {order.mpPaymentId && (
                  <p className="text-[11px] text-neutral-400 pt-1">
                    Comprobante de pago: #{order.mpPaymentId}
                  </p>
                )}
              </div>
            </section>
          </div>
        )}
      </main>

      <Footer />
    </div>
  );
}
