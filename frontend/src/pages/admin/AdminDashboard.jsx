import { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import {
  RefreshCw,
  DollarSign,
  CreditCard,
  Layers,
  Receipt,
  AlertTriangle,
  PackageX,
  Clock,
  Wallet,
  CalendarX2,
  CalendarClock,
  Trophy,
  Sparkles,
  AlertCircle,
} from "lucide-react";
import {
  getAdminFees,
  getDashboardRankings,
  getDashboardSummary,
} from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import {
  getCurrentPeriodAr,
  getStartOfMonthArIso,
  getTodayArIso,
} from "../../utils/dateAr";
import { DailySalesChart } from "../../components/admin/DailySalesChart";
import { MonthlyFeesSection } from "../../components/admin/MonthlyFeesSection";

const PAYMENT_METHOD_META = [
  { key: "CASH", label: "Efectivo", color: "bg-accent-green-400" },
  { key: "CARD", label: "Tarjeta", color: "bg-secondary-blue-400" },
  { key: "TRANSFER_QR", label: "Transfer / QR", color: "bg-secondary-purple-400" },
  { key: "MERCADOPAGO", label: "MercadoPago", color: "bg-primary-400" },
];

const CHANNEL_META = [
  { key: "IN_STORE", label: "Local Físico", color: "bg-primary-400" },
  { key: "WEB", label: "Tienda Web", color: "bg-secondary-blue-400" },
  { key: "ONLINE_IG_LIVE", label: "IG Live", color: "bg-secondary-purple-400" },
];

function buildBreakdown(items = [], metaList, keyField) {
  const byKey = new Map();
  if (Array.isArray(items)) {
    items.forEach((item) => {
      if (item && item[keyField]) {
        byKey.set(item[keyField], {
          orderCount: Number(item.orderCount) || 0,
          totalAmount: Number(item.totalAmount) || 0,
        });
      }
    });
  }

  const totalAmount = metaList.reduce(
    (sum, meta) => sum + (byKey.get(meta.key)?.totalAmount || 0),
    0
  );

  return metaList.map((meta) => {
    const entry = byKey.get(meta.key) || { orderCount: 0, totalAmount: 0 };
    const percentage =
      totalAmount > 0 ? Math.round((entry.totalAmount / totalAmount) * 100) : 0;
    return {
      ...meta,
      orderCount: entry.orderCount,
      totalAmount: entry.totalAmount,
      percentage,
    };
  });
}

export function AdminDashboard() {
  const [fromDate, setFromDate] = useState(getStartOfMonthArIso);
  const [toDate, setToDate] = useState(getTodayArIso);

  const [summary, setSummary] = useState(null);
  const [rankings, setRankings] = useState(null);
  const [dashboardLoading, setDashboardLoading] = useState(true);
  const [dashboardError, setDashboardError] = useState("");

  const [feePeriod, setFeePeriod] = useState(getCurrentPeriodAr);
  const [fees, setFees] = useState([]);
  const [feesLoading, setFeesLoading] = useState(true);
  const [feesError, setFeesError] = useState("");

  const loadDashboard = useCallback(async (from, to) => {
    setDashboardLoading(true);
    setDashboardError("");
    try {
      const [summaryData, rankingsData] = await Promise.all([
        getDashboardSummary({ from, to }),
        getDashboardRankings({ from, to, limit: 5 }),
      ]);
      setSummary(summaryData);
      setRankings(rankingsData);
    } catch (err) {
      setDashboardError(
        err?.detail || "No pudimos cargar las métricas del panel de control."
      );
    } finally {
      setDashboardLoading(false);
    }
  }, []);

  const loadFees = useCallback(async (period) => {
    setFeesLoading(true);
    setFeesError("");
    try {
      const data = await getAdminFees(period);
      setFees(Array.isArray(data) ? data : []);
    } catch (err) {
      setFeesError(
        err?.detail || "No pudimos cargar el estado de las cuotas mensuales."
      );
    } finally {
      setFeesLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard(fromDate, toDate);
    // Initial load with default AR month range; subsequent fetches trigger via form submit
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    loadFees(feePeriod);
  }, [feePeriod, loadFees]);

  const handleApplyFilter = (e) => {
    e.preventDefault();
    loadDashboard(fromDate, toDate);
  };

  const handleFeePaid = () => {
    loadFees(feePeriod);
    loadDashboard(fromDate, toDate);
  };

  const paymentBreakdown = useMemo(
    () =>
      buildBreakdown(
        summary?.salesByPaymentMethod,
        PAYMENT_METHOD_META,
        "paymentMethod"
      ),
    [summary]
  );

  const channelBreakdown = useMemo(
    () => buildBreakdown(summary?.salesByChannel, CHANNEL_META, "channel"),
    [summary]
  );

  const alerts = summary?.alerts;

  return (
    <div className="max-w-7xl mx-auto space-y-6">
      {/* Header & Date Filter */}
      <div className="flex flex-col lg:flex-row lg:items-end justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl sm:text-3xl font-bold text-neutral-700">
            Panel de control
          </h1>
          <p className="text-sm text-neutral-400 mt-0.5">
            Resumen financiero percibido, alertas operativas y control de cuotas
          </p>
        </div>

        <form
          onSubmit={handleApplyFilter}
          className="flex flex-wrap items-end gap-2.5 bg-white p-3 rounded-2xl border border-neutral-100 shadow-xs"
        >
          <div className="space-y-1">
            <label
              htmlFor="dashboard-from"
              className="block text-[11px] font-semibold text-neutral-400"
            >
              Desde
            </label>
            <input
              id="dashboard-from"
              type="date"
              value={fromDate}
              onChange={(e) => setFromDate(e.target.value)}
              className="px-3 py-1.5 text-xs font-semibold rounded-xl border border-neutral-200 text-neutral-700 focus:outline-none focus:border-primary-400"
            />
          </div>

          <div className="space-y-1">
            <label
              htmlFor="dashboard-to"
              className="block text-[11px] font-semibold text-neutral-400"
            >
              Hasta
            </label>
            <input
              id="dashboard-to"
              type="date"
              value={toDate}
              onChange={(e) => setToDate(e.target.value)}
              className="px-3 py-1.5 text-xs font-semibold rounded-xl border border-neutral-200 text-neutral-700 focus:outline-none focus:border-primary-400"
            />
          </div>

          <button
            type="submit"
            disabled={dashboardLoading}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-primary-400 hover:bg-primary-500 text-white text-xs font-semibold transition-colors cursor-pointer disabled:opacity-70"
          >
            <RefreshCw
              className={`w-3.5 h-3.5 ${dashboardLoading ? "animate-spin" : ""}`}
            />
            Actualizar
          </button>
        </form>
      </div>

      {dashboardError && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-2xl border border-accent-red-200 bg-accent-red-100/40 px-4 py-3 text-sm text-accent-red-600"
        >
          <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-accent-red-400" />
          <span>{dashboardError}</span>
        </div>
      )}

      {/* 4 Core KPI Cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
        {/* KPI 1: Ventas Totales + Ingresos Propios */}
        <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-neutral-300">
              Ventas Totales
            </span>
            <div className="w-9 h-9 rounded-xl bg-primary-100/70 text-primary-500 flex items-center justify-center">
              <DollarSign className="w-5 h-5" />
            </div>
          </div>

          {dashboardLoading && !summary ? (
            <div className="h-16 mt-3 rounded-xl bg-neutral-100/60 animate-pulse" />
          ) : (
            <div className="mt-3">
              <div className="font-heading text-2xl sm:text-3xl font-bold text-neutral-700">
                {formatArs(summary?.grossRevenue ?? 0)}
              </div>
              <div className="mt-3 pt-3 border-t border-neutral-100 space-y-1 text-xs">
                <div className="flex items-center justify-between">
                  <span className="text-neutral-400 font-medium">
                    Ingresos propios tienda
                  </span>
                  <span className="font-bold text-primary-500">
                    {formatArs(summary?.storeOwnTotalIncome ?? 0)}
                  </span>
                </div>
                <div className="flex items-center justify-between text-[11px] text-neutral-300">
                  <span>Comisiones: {formatArs(summary?.storeCommissionsIncome ?? 0)}</span>
                  <span>Cuotas: {formatArs(summary?.monthlyFeesIncome ?? 0)}</span>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* KPI 2: Desglose por Método de Pago */}
        <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-neutral-300">
              Método de Pago
            </span>
            <div className="w-9 h-9 rounded-xl bg-secondary-blue-100/70 text-secondary-blue-400 flex items-center justify-center">
              <CreditCard className="w-5 h-5" />
            </div>
          </div>

          {dashboardLoading && !summary ? (
            <div className="h-24 mt-3 rounded-xl bg-neutral-100/60 animate-pulse" />
          ) : (
            <div className="mt-3 space-y-3">
              <div className="h-2.5 w-full rounded-full bg-neutral-100 overflow-hidden flex">
                {paymentBreakdown.map((item) =>
                  item.percentage > 0 ? (
                    <div
                      key={item.key}
                      className={`${item.color} h-full`}
                      style={{ width: `${item.percentage}%` }}
                      title={`${item.label}: ${formatArs(item.totalAmount)} (${item.percentage}%)`}
                    />
                  ) : null
                )}
              </div>

              <div className="space-y-1.5 text-xs">
                {paymentBreakdown.map((item) => (
                  <div
                    key={item.key}
                    className="flex items-center justify-between gap-2"
                  >
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${item.color}`}
                      />
                      <span className="text-neutral-500 truncate">
                        {item.label}
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <span className="font-semibold text-neutral-700">
                        {formatArs(item.totalAmount)}
                      </span>
                      <span className="text-[11px] text-neutral-300 w-8 text-right">
                        {item.percentage}%
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* KPI 3: Desglose por Canal de Venta */}
        <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-neutral-300">
              Canal de Venta
            </span>
            <div className="w-9 h-9 rounded-xl bg-secondary-purple-100/70 text-secondary-purple-400 flex items-center justify-center">
              <Layers className="w-5 h-5" />
            </div>
          </div>

          {dashboardLoading && !summary ? (
            <div className="h-24 mt-3 rounded-xl bg-neutral-100/60 animate-pulse" />
          ) : (
            <div className="mt-3 space-y-3">
              <div className="h-2.5 w-full rounded-full bg-neutral-100 overflow-hidden flex">
                {channelBreakdown.map((item) =>
                  item.percentage > 0 ? (
                    <div
                      key={item.key}
                      className={`${item.color} h-full`}
                      style={{ width: `${item.percentage}%` }}
                      title={`${item.label}: ${formatArs(item.totalAmount)} (${item.percentage}%)`}
                    />
                  ) : null
                )}
              </div>

              <div className="space-y-1.5 text-xs">
                {channelBreakdown.map((item) => (
                  <div
                    key={item.key}
                    className="flex items-center justify-between gap-2"
                  >
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${item.color}`}
                      />
                      <span className="text-neutral-500 truncate">
                        {item.label}
                      </span>
                    </div>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <span className="font-semibold text-neutral-700">
                        {formatArs(item.totalAmount)}
                      </span>
                      <span className="text-[11px] text-neutral-300 w-8 text-right">
                        {item.percentage}%
                      </span>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* KPI 4: Transacciones & Ticket Promedio */}
        <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 flex flex-col justify-between">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wide text-neutral-300">
              Transacciones
            </span>
            <div className="w-9 h-9 rounded-xl bg-accent-green-100/70 text-accent-green-600 flex items-center justify-center">
              <Receipt className="w-5 h-5" />
            </div>
          </div>

          {dashboardLoading && !summary ? (
            <div className="h-16 mt-3 rounded-xl bg-neutral-100/60 animate-pulse" />
          ) : (
            <div className="mt-3">
              <div className="font-heading text-2xl sm:text-3xl font-bold text-neutral-700">
                {summary?.orderCount ?? 0}
              </div>
              <p className="text-xs text-neutral-300 mt-0.5">
                Órdenes cobradas en el período
              </p>
              <div className="mt-3 pt-3 border-t border-neutral-100 flex items-center justify-between text-xs">
                <span className="text-neutral-400 font-medium">
                  Ticket promedio
                </span>
                <span className="font-bold text-neutral-700">
                  {formatArs(summary?.averageTicket ?? 0)}
                </span>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Real-time Operational Alerts */}
      <section className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 sm:p-6">
        <div className="mb-4">
          <h2 className="font-heading text-lg font-bold text-neutral-700 flex items-center gap-2">
            <AlertTriangle className="w-5 h-5 text-accent-yellow-400" />
            Alertas operativas en tiempo real
          </h2>
          <p className="text-xs text-neutral-300 mt-0.5">
            Estado actual de la operación independientemente del rango de fechas filtrado
          </p>
        </div>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <AlertBadgeCard
            to="/admin/ordenes?status=PAID_PENDING_DISPATCH"
            icon={Clock}
            label="Pendientes despacho"
            value={alerts?.ordersPendingDispatch ?? 0}
            tone={(alerts?.ordersPendingDispatch ?? 0) > 0 ? "yellow" : "neutral"}
          />
          <AlertBadgeCard
            to="/admin/ordenes?status=PAID_STOCK_CONFLICT"
            icon={AlertTriangle}
            label="Conflicto de stock"
            value={alerts?.ordersWithStockConflict ?? 0}
            tone={(alerts?.ordersWithStockConflict ?? 0) > 0 ? "red" : "neutral"}
          />
          <AlertBadgeCard
            to="/admin/ordenes?status=RESERVED_IG_LIVE"
            icon={CalendarX2}
            label="IG Live vencidas"
            value={alerts?.overdueIgLiveReservations ?? 0}
            tone={(alerts?.overdueIgLiveReservations ?? 0) > 0 ? "red" : "neutral"}
          />
          <AlertBadgeCard
            to="/admin/catalogo"
            icon={PackageX}
            label="Stock agotado (Rojo)"
            value={alerts?.redStockProducts ?? 0}
            tone={(alerts?.redStockProducts ?? 0) > 0 ? "red" : "neutral"}
          />
          <AlertBadgeCard
            to="/admin/catalogo"
            icon={AlertTriangle}
            label="Stock bajo (Amarillo)"
            value={alerts?.yellowStockProducts ?? 0}
            tone={(alerts?.yellowStockProducts ?? 0) > 0 ? "yellow" : "neutral"}
          />
          <AlertBadgeCard
            to="/admin/cuenta-corriente"
            icon={Wallet}
            label="Deuda emprendedores"
            value={formatArs(alerts?.totalMerchantDebt ?? 0)}
            tone={Number(alerts?.totalMerchantDebt ?? 0) > 0 ? "purple" : "neutral"}
          />
          <AlertBadgeCard
            icon={CalendarX2}
            label="Cuotas vencidas (mes)"
            value={alerts?.currentMonthOverdueFees ?? 0}
            tone={(alerts?.currentMonthOverdueFees ?? 0) > 0 ? "red" : "neutral"}
          />
          <AlertBadgeCard
            icon={CalendarClock}
            label="Cuotas pendientes (mes)"
            value={alerts?.currentMonthPendingFees ?? 0}
            tone={(alerts?.currentMonthPendingFees ?? 0) > 0 ? "yellow" : "neutral"}
          />
        </div>
      </section>

      {/* Daily Sales SVG Chart */}
      <DailySalesChart
        series={summary?.dailySeries || []}
        loading={dashboardLoading && !summary}
      />

      {/* Monthly Fees Control */}
      <MonthlyFeesSection
        period={feePeriod}
        onPeriodChange={setFeePeriod}
        fees={fees}
        loading={feesLoading}
        error={feesError}
        onRefresh={() => loadFees(feePeriod)}
        onFeePaid={handleFeePaid}
      />

      {/* Period Rankings */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        {/* Top Merchants */}
        <section className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 sm:p-6">
          <h2 className="font-heading text-base font-bold text-neutral-700 flex items-center gap-2 mb-4">
            <Trophy className="w-4 h-4 text-primary-400" />
            Top Emprendedores del período
          </h2>

          {dashboardLoading && !rankings ? (
            <div className="space-y-2">
              {[1, 2, 3].map((i) => (
                <div
                  key={i}
                  className="h-11 rounded-xl bg-neutral-100/60 animate-pulse"
                />
              ))}
            </div>
          ) : (rankings?.topMerchants || []).length === 0 ? (
            <p className="text-xs text-neutral-300 py-6 text-center">
              Sin ventas registradas para emprendedores en este período.
            </p>
          ) : (
            <div className="divide-y divide-neutral-100">
              {rankings.topMerchants.map((merchant, idx) => (
                <div
                  key={merchant.merchantId}
                  className="py-2.5 flex items-center justify-between gap-3"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <span className="w-6 h-6 rounded-full bg-primary-100/70 text-primary-500 text-xs font-bold flex items-center justify-center shrink-0">
                      {idx + 1}
                    </span>
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-neutral-700 truncate">
                        {merchant.merchantDisplayName}
                      </p>
                      <p className="text-[11px] text-neutral-300">
                        {merchant.unitsSold} u. · {merchant.orderCount}{" "}
                        {merchant.orderCount === 1 ? "orden" : "órdenes"} ·
                        Comisión {formatArs(merchant.storeCommissions)}
                      </p>
                    </div>
                  </div>
                  <span className="text-sm font-bold text-neutral-700 shrink-0">
                    {formatArs(merchant.grossRevenue)}
                  </span>
                </div>
              ))}
            </div>
          )}
        </section>

        {/* Top Products */}
        <section className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 sm:p-6">
          <h2 className="font-heading text-base font-bold text-neutral-700 flex items-center gap-2 mb-4">
            <Sparkles className="w-4 h-4 text-secondary-purple-400" />
            Top Productos del período
          </h2>

          {dashboardLoading && !rankings ? (
            <div className="space-y-2">
              {[1, 2, 3].map((i) => (
                <div
                  key={i}
                  className="h-11 rounded-xl bg-neutral-100/60 animate-pulse"
                />
              ))}
            </div>
          ) : (rankings?.topProducts || []).length === 0 ? (
            <p className="text-xs text-neutral-300 py-6 text-center">
              Sin productos vendidos en este período.
            </p>
          ) : (
            <div className="divide-y divide-neutral-100">
              {rankings.topProducts.map((product, idx) => (
                <div
                  key={product.productId}
                  className="py-2.5 flex items-center justify-between gap-3"
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <span className="w-6 h-6 rounded-full bg-secondary-purple-100 text-secondary-purple-400 text-xs font-bold flex items-center justify-center shrink-0">
                      {idx + 1}
                    </span>
                    <div className="min-w-0">
                      <p className="text-sm font-semibold text-neutral-700 truncate">
                        {product.productName}
                      </p>
                      <p className="text-[11px] text-neutral-300 truncate">
                        {product.sku} · {product.merchantDisplayName} ·{" "}
                        {product.unitsSold} u.
                      </p>
                    </div>
                  </div>
                  <span className="text-sm font-bold text-neutral-700 shrink-0">
                    {formatArs(product.grossRevenue)}
                  </span>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}

const ALERT_TONES = {
  red: "border-accent-red-200 bg-accent-red-100/35 text-accent-red-600",
  yellow: "border-accent-yellow-200 bg-accent-yellow-100/40 text-accent-yellow-700",
  purple: "border-secondary-purple-200 bg-secondary-purple-100/45 text-secondary-purple-500",
  neutral: "border-neutral-100 bg-neutral-100/35 text-neutral-500",
};

function AlertBadgeCard({ to, icon: Icon, label, value, tone = "neutral" }) {
  const toneClass = ALERT_TONES[tone] || ALERT_TONES.neutral;
  const content = (
    <div
      className={`rounded-xl border p-3.5 transition-all h-full flex flex-col justify-between ${toneClass} ${
        to ? "hover:shadow-xs" : ""
      }`}
    >
      <div className="flex items-center justify-between gap-2">
        <span className="text-[11px] font-semibold leading-tight">{label}</span>
        <Icon className="w-4 h-4 shrink-0 opacity-80" />
      </div>
      <div className="font-heading text-lg sm:text-xl font-bold mt-2">
        {value}
      </div>
    </div>
  );

  if (to) {
    return (
      <Link to={to} className="block">
        {content}
      </Link>
    );
  }
  return content;
}
