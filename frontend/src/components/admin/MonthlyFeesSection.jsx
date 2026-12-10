import { useState } from "react";
import {
  CalendarClock,
  CheckCircle2,
  MessageCircle,
  CreditCard,
  RefreshCw,
} from "lucide-react";
import { formatArs } from "../../utils/formatters";
import {
  buildFeeReminderWhatsappUrl,
  formatDisplayDateAr,
} from "../../utils/dateAr";
import { FeePaymentModal } from "./FeePaymentModal";

const STATUS_BADGES = {
  PAID: {
    label: "PAGADA",
    classes: "bg-accent-green-100/70 text-accent-green-700 border-accent-green-200",
  },
  PENDING: {
    label: "PENDIENTE",
    classes:
      "bg-accent-yellow-100/80 text-accent-yellow-700 border-accent-yellow-200",
  },
  OVERDUE: {
    label: "VENCIDA",
    classes: "bg-accent-red-100/80 text-accent-red-600 border-accent-red-200",
  },
};

const FEE_METHOD_LABELS = {
  CASH: "Efectivo",
  TRANSFER_QR: "Transfer / QR",
};

export function MonthlyFeesSection({
  period,
  onPeriodChange,
  fees = [],
  loading = false,
  error = "",
  onRefresh,
  onFeePaid,
}) {
  const [selectedFee, setSelectedFee] = useState(null);

  const paidCount = fees.filter((f) => f.status === "PAID").length;
  const pendingCount = fees.filter((f) => f.status === "PENDING").length;
  const overdueCount = fees.filter((f) => f.status === "OVERDUE").length;

  return (
    <section className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 sm:p-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 mb-5">
        <div>
          <h2 className="font-heading text-lg font-bold text-neutral-700 flex items-center gap-2">
            <CalendarClock className="w-5 h-5 text-primary-400" />
            Control de cuotas mensuales
          </h2>
          <p className="text-xs text-neutral-300 mt-0.5">
            Alquiler mensual de espacio independiente de la cuenta corriente de ventas
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1.5 text-xs">
            <span className="px-2.5 py-1 rounded-full bg-accent-green-100/60 text-accent-green-700 font-semibold">
              {paidCount} pagadas
            </span>
            {pendingCount > 0 && (
              <span className="px-2.5 py-1 rounded-full bg-accent-yellow-100/70 text-accent-yellow-700 font-semibold">
                {pendingCount} pendientes
              </span>
            )}
            {overdueCount > 0 && (
              <span className="px-2.5 py-1 rounded-full bg-accent-red-100/70 text-accent-red-600 font-semibold">
                {overdueCount} vencidas
              </span>
            )}
          </div>

          <input
            type="month"
            aria-label="Período de cuotas"
            value={period}
            onChange={(e) => onPeriodChange(e.target.value)}
            className="px-3 py-1.5 text-xs font-semibold rounded-xl border border-neutral-200 text-neutral-600 bg-white focus:outline-none focus:border-primary-400"
          />

          <button
            type="button"
            onClick={onRefresh}
            disabled={loading}
            className="p-2 rounded-xl border border-neutral-200 text-neutral-500 hover:bg-neutral-100/70 cursor-pointer disabled:opacity-60"
            title="Actualizar cuotas"
            aria-label="Actualizar cuotas"
          >
            <RefreshCw className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
          </button>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-4 rounded-xl border border-accent-red-200 bg-accent-red-100/40 px-4 py-3 text-xs text-accent-red-600"
        >
          {error}
        </div>
      )}

      {loading && fees.length === 0 ? (
        <div className="space-y-2.5">
          {[1, 2, 3].map((row) => (
            <div
              key={row}
              className="h-12 rounded-xl bg-neutral-100/60 animate-pulse"
            />
          ))}
        </div>
      ) : fees.length === 0 ? (
        <div className="py-10 text-center text-sm text-neutral-300 border border-dashed border-neutral-200 rounded-xl">
          No hay emprendedores con cuota mensual configurada para este período.
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-neutral-100 text-[11px] uppercase tracking-wider text-neutral-300 font-semibold">
                <th className="py-2.5 pr-4">Emprendedor</th>
                <th className="py-2.5 px-3">Monto esperado</th>
                <th className="py-2.5 px-3">Vencimiento</th>
                <th className="py-2.5 px-3">Estado</th>
                <th className="py-2.5 pl-3 text-right">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-neutral-100 text-sm">
              {fees.map((fee) => {
                const badge = STATUS_BADGES[fee.status] || STATUS_BADGES.PENDING;
                const waUrl = buildFeeReminderWhatsappUrl(fee);
                const isPaid = fee.status === "PAID";

                return (
                  <tr
                    key={fee.merchantId}
                    className="hover:bg-neutral-100/30 transition-colors"
                  >
                    <td className="py-3 pr-4">
                      <div className="font-semibold text-neutral-700">
                        {fee.merchantDisplayName}
                      </div>
                      <div className="text-xs text-neutral-300">
                        Prefijo {fee.skuPrefix}
                        {!fee.isActive && " · Inactivo"}
                      </div>
                    </td>

                    <td className="py-3 px-3 font-semibold text-neutral-700 whitespace-nowrap">
                      {formatArs(isPaid ? fee.paidAmount ?? fee.expectedAmount : fee.expectedAmount)}
                      {isPaid && fee.paymentMethod && (
                        <div className="text-[11px] font-normal text-neutral-400">
                          {FEE_METHOD_LABELS[fee.paymentMethod] || fee.paymentMethod}
                        </div>
                      )}
                    </td>

                    <td className="py-3 px-3 text-neutral-500 whitespace-nowrap">
                      {formatDisplayDateAr(fee.dueDate)}
                    </td>

                    <td className="py-3 px-3 whitespace-nowrap">
                      <span
                        className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${badge.classes}`}
                      >
                        {badge.label}
                      </span>
                    </td>

                    <td className="py-3 pl-3 text-right whitespace-nowrap">
                      <div className="inline-flex items-center justify-end gap-2">
                        {isPaid ? (
                          <span className="inline-flex items-center gap-1 text-xs font-semibold text-accent-green-600 px-2.5 py-1.5">
                            <CheckCircle2 className="w-4 h-4" />
                            Cobrada
                          </span>
                        ) : (
                          <>
                            <button
                              type="button"
                              onClick={() => setSelectedFee(fee)}
                              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-primary-400 hover:bg-primary-500 text-white text-xs font-semibold transition-colors cursor-pointer"
                            >
                              <CreditCard className="w-3.5 h-3.5" />
                              Cobrar
                            </button>

                            {waUrl ? (
                              <a
                                href={waUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-accent-green-300 bg-accent-green-100/40 hover:bg-accent-green-100/80 text-accent-green-700 text-xs font-semibold transition-colors"
                                title={`Enviar recordatorio por WhatsApp a ${fee.contactPhone}`}
                              >
                                <MessageCircle className="w-3.5 h-3.5" />
                                Notificar
                              </a>
                            ) : (
                              <button
                                type="button"
                                disabled
                                title="Sin teléfono registrado"
                                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl border border-neutral-200 bg-neutral-100/60 text-neutral-300 text-xs font-semibold cursor-not-allowed"
                              >
                                <MessageCircle className="w-3.5 h-3.5" />
                                Notificar
                              </button>
                            )}
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      {selectedFee && (
        <FeePaymentModal
          fee={selectedFee}
          onClose={() => setSelectedFee(null)}
          onSuccess={() => {
            setSelectedFee(null);
            onFeePaid();
          }}
        />
      )}
    </section>
  );
}
