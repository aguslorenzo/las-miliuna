import { useCallback, useEffect, useState } from "react";
import { useSearchParams } from "react-router-dom";
import {
  ShoppingBag,
  Search,
  RefreshCw,
  Loader2,
  AlertCircle,
  Clock,
  ChevronLeft,
  ChevronRight,
  Eye,
  X,
} from "lucide-react";
import { listAdminOrders } from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { formatDateTimeAr } from "../../utils/dateAr";
import { OrderDetailDrawer } from "../../components/admin/OrderDetailDrawer";

const PAGE_SIZE = 20;

const STATUS_OPTIONS = [
  { value: "", label: "Todos los estados" },
  { value: "PENDING_PAYMENT", label: "Pendiente de pago" },
  { value: "RESERVED_IG_LIVE", label: "Reserva IG Live" },
  { value: "PAID", label: "Pagada" },
  { value: "PAID_PENDING_DISPATCH", label: "Pendiente despacho" },
  { value: "PAID_STOCK_CONFLICT", label: "Conflicto de stock" },
  { value: "READY_FOR_PICKUP", label: "Lista para retiro" },
  { value: "SHIPPED", label: "Enviada" },
  { value: "COMPLETED", label: "Completada" },
  { value: "CANCELLED", label: "Cancelada" },
  { value: "EXPIRED", label: "Expirada" },
];

const CHANNEL_OPTIONS = [
  { value: "", label: "Todos los canales" },
  { value: "IN_STORE", label: "Local / POS" },
  { value: "WEB", label: "Tienda Web" },
  { value: "ONLINE_IG_LIVE", label: "Instagram Live" },
];

const STATUS_BADGES = {
  PENDING_PAYMENT: {
    label: "Pendiente pago",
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
    label: "Conflicto stock",
    cls: "bg-accent-red-100 text-accent-red-700 border-accent-red-200",
  },
  READY_FOR_PICKUP: {
    label: "Lista retiro",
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

const CHANNEL_BADGES = {
  WEB: { label: "Web", cls: "bg-primary-100/60 text-primary-600" },
  IN_STORE: { label: "Local", cls: "bg-neutral-100 text-neutral-600" },
  ONLINE_IG_LIVE: { label: "IG Live", cls: "bg-secondary-purple-100 text-primary-600" },
};

const PAYMENT_LABELS = {
  CASH: "Efectivo",
  CARD: "Tarjeta",
  TRANSFER_QR: "Transferencia / QR",
  MERCADOPAGO: "Mercado Pago",
};

export function AdminOrders() {
  const [searchParams, setSearchParams] = useSearchParams();

  const statusParam = searchParams.get("status") || "";
  const channelParam = searchParams.get("channel") || "";
  const qParam = searchParams.get("q") || "";
  const fromParam = searchParams.get("from") || "";
  const toParam = searchParams.get("to") || "";
  const pageParam = Math.max(0, Number(searchParams.get("page") || 0) || 0);

  const [searchInput, setSearchInput] = useState(qParam);
  const [orders, setOrders] = useState([]);
  const [pageInfo, setPageInfo] = useState({ number: 0, totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [selectedOrderId, setSelectedOrderId] = useState(null);

  // Sync local input when URL q changes externally
  useEffect(() => {
    setSearchInput(qParam);
  }, [qParam]);

  const updateParams = useCallback(
    (updates, resetPage = true) => {
      const next = new URLSearchParams(searchParams);
      Object.entries(updates).forEach(([key, value]) => {
        if (value === undefined || value === null || String(value).trim() === "") {
          next.delete(key);
        } else {
          next.set(key, String(value));
        }
      });
      if (resetPage) {
        next.delete("page");
      }
      setSearchParams(next, { replace: true });
    },
    [searchParams, setSearchParams]
  );

  // Debounce searchInput -> URL q
  useEffect(() => {
    const timer = setTimeout(() => {
      const trimmed = searchInput.trim();
      if (trimmed !== qParam) {
        updateParams({ q: trimmed }, true);
      }
    }, 350);
    return () => clearTimeout(timer);
  }, [searchInput, qParam, updateParams]);

  const loadOrders = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await listAdminOrders({
        status: statusParam || undefined,
        channel: channelParam || undefined,
        q: qParam || undefined,
        from: fromParam || undefined,
        to: toParam || undefined,
        page: pageParam,
        size: PAGE_SIZE,
      });
      setOrders(Array.isArray(data?.content) ? data.content : []);
      setPageInfo({
        number: data?.number ?? 0,
        totalPages: data?.totalPages ?? 0,
        totalElements: data?.totalElements ?? 0,
      });
    } catch (err) {
      setError(err?.detail || "No pudimos cargar el listado de órdenes.");
    } finally {
      setLoading(false);
    }
  }, [statusParam, channelParam, qParam, fromParam, toParam, pageParam]);

  useEffect(() => {
    loadOrders();
  }, [loadOrders]);

  const hasActiveFilters = Boolean(statusParam || channelParam || qParam || fromParam || toParam);

  const clearAllFilters = () => {
    setSearchInput("");
    setSearchParams(new URLSearchParams(), { replace: true });
  };

  const handleOrderUpdated = () => {
    loadOrders();
  };

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700 flex items-center gap-2">
            <ShoppingBag className="w-6 h-6 text-primary-500" />
            Bandeja de Órdenes y Despachos
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Gestioná ventas presenciales, pedidos web, cobro de reservas IG Live y despachos.
          </p>
        </div>

        <button
          type="button"
          onClick={loadOrders}
          disabled={loading}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer self-start sm:self-auto"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
          Actualizar
        </button>
      </div>

      {/* Filters bar */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-2xs p-4 space-y-3">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-12 gap-3">
          <div className="lg:col-span-4 relative">
            <Search className="w-4 h-4 text-neutral-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="N° de orden, clienta o @instagram..."
              className="w-full pl-9 pr-3 py-2 text-xs sm:text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
          </div>

          <div className="lg:col-span-3">
            <select
              value={statusParam}
              onChange={(e) => updateParams({ status: e.target.value }, true)}
              aria-label="Filtrar por estado"
              className="w-full px-3 py-2 text-xs sm:text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
            >
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div className="lg:col-span-2">
            <select
              value={channelParam}
              onChange={(e) => updateParams({ channel: e.target.value }, true)}
              aria-label="Filtrar por canal"
              className="w-full px-3 py-2 text-xs sm:text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
            >
              {CHANNEL_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div className="lg:col-span-3 grid grid-cols-2 gap-2">
            <input
              type="date"
              value={fromParam}
              onChange={(e) => updateParams({ from: e.target.value }, true)}
              aria-label="Fecha desde"
              title="Desde (horario Argentina)"
              className="w-full px-2.5 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
            <input
              type="date"
              value={toParam}
              onChange={(e) => updateParams({ to: e.target.value }, true)}
              aria-label="Fecha hasta"
              title="Hasta (horario Argentina)"
              className="w-full px-2.5 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
          </div>
        </div>

        {hasActiveFilters && (
          <div className="flex items-center justify-between pt-1">
            <span className="text-xs text-neutral-400">
              {pageInfo.totalElements} orden(es) encontradas con los filtros actuales
            </span>
            <button
              type="button"
              onClick={clearAllFilters}
              className="inline-flex items-center gap-1 text-xs font-semibold text-primary-500 hover:text-primary-600 cursor-pointer"
            >
              <X className="w-3.5 h-3.5" />
              Limpiar filtros
            </button>
          </div>
        )}
      </div>

      {error && (
        <div
          role="alert"
          className="p-4 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
        >
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Orders table */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-2xs overflow-hidden">
        {loading && orders.length === 0 ? (
          <div className="py-16 flex flex-col items-center justify-center text-neutral-400 gap-2">
            <Loader2 className="w-6 h-6 animate-spin text-primary-400" />
            <span className="text-xs">Cargando órdenes...</span>
          </div>
        ) : orders.length === 0 ? (
          <div className="py-16 text-center text-neutral-400 space-y-1">
            <p className="text-sm font-semibold text-neutral-600">
              No hay órdenes que coincidan con la búsqueda
            </p>
            <p className="text-xs">Probá ajustando el estado, canal o rango de fechas.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-neutral-50/80 text-neutral-500 border-b border-neutral-100">
                <tr>
                  <th className="px-4 py-3 font-bold">Orden</th>
                  <th className="px-4 py-3 font-bold">Fecha</th>
                  <th className="px-4 py-3 font-bold">Canal</th>
                  <th className="px-4 py-3 font-bold">Clienta</th>
                  <th className="px-4 py-3 font-bold">Estado</th>
                  <th className="px-4 py-3 font-bold">Pago / Entrega</th>
                  <th className="px-4 py-3 font-bold text-right">Total</th>
                  <th className="px-4 py-3 font-bold text-right">Acción</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-neutral-100">
                {orders.map((order) => {
                  const st = STATUS_BADGES[order.status] || STATUS_BADGES.PENDING_PAYMENT;
                  const ch = CHANNEL_BADGES[order.channel] || {
                    label: order.channel,
                    cls: "bg-neutral-100 text-neutral-600",
                  };

                  return (
                    <tr
                      key={order.id}
                      onClick={() => setSelectedOrderId(order.id)}
                      className={`hover:bg-primary-100/20 transition-colors cursor-pointer ${
                        order.isReservationOverdue ? "bg-accent-red-100/25" : ""
                      }`}
                    >
                      <td className="px-4 py-3 font-mono font-bold text-neutral-800 whitespace-nowrap">
                        #{order.orderNumber}
                      </td>
                      <td className="px-4 py-3 text-neutral-500 whitespace-nowrap">
                        {formatDateTimeAr(order.createdAt)}
                      </td>
                      <td className="px-4 py-3 whitespace-nowrap">
                        <span
                          className={`inline-block px-2 py-0.5 rounded-md text-[11px] font-bold ${ch.cls}`}
                        >
                          {ch.label}
                        </span>
                      </td>
                      <td className="px-4 py-3 max-w-[190px]">
                        <p className="font-semibold text-neutral-700 truncate">
                          {order.customerName || order.customerIgHandle || "Consumidor final"}
                        </p>
                        {order.customerIgHandle && order.customerName && (
                          <p className="text-[11px] text-primary-500 truncate">
                            {order.customerIgHandle}
                          </p>
                        )}
                      </td>
                      <td className="px-4 py-3 whitespace-nowrap">
                        <div className="flex flex-col items-start gap-1">
                          <span
                            className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${st.cls}`}
                          >
                            {st.label}
                          </span>
                          {order.isReservationOverdue && (
                            <span className="inline-flex items-center gap-1 text-[10px] font-bold text-accent-red-600">
                              <Clock className="w-3 h-3" />
                              Vencida ({formatDateTimeAr(order.reservationExpiresAt)})
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-neutral-500 whitespace-nowrap">
                        <div>
                          {order.paymentMethod
                            ? PAYMENT_LABELS[order.paymentMethod] || order.paymentMethod
                            : "Sin pagar"}
                        </div>
                        <div className="text-[11px] text-neutral-400">
                          {order.fulfillmentType === "SHIPPING" ? "Envío" : "Retiro en local"}
                        </div>
                      </td>
                      <td className="px-4 py-3 text-right font-bold text-neutral-800 whitespace-nowrap">
                        {formatArs(order.totalAmount)}
                      </td>
                      <td className="px-4 py-3 text-right whitespace-nowrap">
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation();
                            setSelectedOrderId(order.id);
                          }}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-primary-600 bg-primary-100/60 hover:bg-primary-100 cursor-pointer"
                        >
                          <Eye className="w-3.5 h-3.5" />
                          Ver
                        </button>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination */}
        {pageInfo.totalPages > 1 && (
          <div className="px-4 py-3 border-t border-neutral-100 flex items-center justify-between text-xs text-neutral-500">
            <span>
              Página {pageInfo.number + 1} de {pageInfo.totalPages} ({pageInfo.totalElements}{" "}
              órdenes)
            </span>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                disabled={pageInfo.number <= 0 || loading}
                onClick={() => updateParams({ page: pageInfo.number - 1 }, false)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
              >
                <ChevronLeft className="w-3.5 h-3.5" />
                Anterior
              </button>
              <button
                type="button"
                disabled={pageInfo.number + 1 >= pageInfo.totalPages || loading}
                onClick={() => updateParams({ page: pageInfo.number + 1 }, false)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
              >
                Siguiente
                <ChevronRight className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Order detail drawer */}
      <OrderDetailDrawer
        orderId={selectedOrderId}
        onClose={() => setSelectedOrderId(null)}
        onOrderUpdated={handleOrderUpdated}
      />
    </div>
  );
}
