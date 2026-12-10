import { useEffect, useState } from "react";
import { X, SlidersHorizontal, Loader2, AlertCircle, CheckCircle2 } from "lucide-react";
import { registerMerchantAdjustment } from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { generateIdempotencyKey } from "../../utils/dateAr";

export function ManualAdjustmentModal({ open, merchant, onClose, onSuccess }) {
  const [amount, setAmount] = useState("");
  const [reason, setReason] = useState("");
  const [idempotencyKey, setIdempotencyKey] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (open && merchant) {
      setAmount("");
      setReason("");
      setIdempotencyKey(generateIdempotencyKey());
      setSubmitting(false);
      setError("");
    }
  }, [open, merchant]);

  if (!open || !merchant) {
    return null;
  }

  const handleAmountChange = (nextRaw) => {
    setAmount(nextRaw);
    setIdempotencyKey(generateIdempotencyKey());
    setError("");
  };

  const numericAmount = Number(amount);
  const isAmountValid =
    amount !== "" && Number.isFinite(numericAmount) && numericAmount !== 0;
  const isReasonValid = reason.trim().length > 0;

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!isAmountValid || !isReasonValid || submitting) return;

    setSubmitting(true);
    setError("");

    try {
      await registerMerchantAdjustment(merchant.merchantId, {
        amount: Number(numericAmount.toFixed(2)),
        reason: reason.trim(),
        idempotencyKey,
      });
      onSuccess?.();
      onClose?.();
    } catch (err) {
      setError(err?.detail || "No pudimos registrar el ajuste manual.");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !submitting) {
          onClose?.();
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="adjustment-modal-title"
        className="w-full max-w-md bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden"
      >
        <div className="px-5 py-4 bg-primary-400 text-white flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <SlidersHorizontal className="w-4 h-4 shrink-0" />
            <h2 id="adjustment-modal-title" className="font-heading text-base font-bold truncate">
              Registrar Ajuste Manual
            </h2>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Cerrar modal"
            className="p-1.5 rounded-lg hover:bg-primary-500 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          <div className="p-3.5 rounded-xl bg-neutral-50 border border-neutral-100 flex items-center justify-between">
            <div className="min-w-0">
              <span className="text-[11px] text-neutral-400 block">Emprendedor</span>
              <strong className="text-sm text-neutral-800 truncate block">
                {merchant.merchantDisplayName}
              </strong>
            </div>
            <div className="text-right shrink-0">
              <span className="text-[11px] text-neutral-400 block">Saldo actual</span>
              <strong className="font-heading text-base text-neutral-800">
                {formatArs(merchant.currentBalance)}
              </strong>
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Monto del ajuste (ARS, positivo o negativo) *
            </label>
            <input
              type="number"
              step="0.01"
              value={amount}
              onChange={(e) => handleAmountChange(e.target.value)}
              required
              placeholder="Ej. -2500 o 1500"
              className="w-full px-3.5 py-2.5 text-sm font-semibold rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
            <p className="text-[11px] text-neutral-400 mt-1">
              Positivo suma al saldo a favor del emprendedor; negativo descuenta de su saldo.
            </p>
          </div>

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Motivo del ajuste *
            </label>
            <textarea
              rows={3}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              required
              maxLength={500}
              placeholder="Ej. Descuento por insumos de packaging entregados en el local..."
              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 resize-none"
            />
          </div>

          {error && (
            <div
              role="alert"
              className="p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-start gap-2"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          <div className="flex items-center justify-end gap-2.5 pt-2 border-t border-neutral-100">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={!isAmountValid || !isReasonValid || submitting}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-50 cursor-pointer"
            >
              {submitting ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <CheckCircle2 className="w-3.5 h-3.5" />
              )}
              {submitting ? "Guardando..." : "Registrar ajuste"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
