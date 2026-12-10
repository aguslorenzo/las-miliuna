import { useState } from "react";
import { X, Banknote, Smartphone, Loader2, AlertCircle } from "lucide-react";
import { payMerchantFee } from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { formatPeriodLabel } from "../../utils/dateAr";

export function FeePaymentModal({ fee, onClose, onSuccess }) {
  const [paymentMethod, setPaymentMethod] = useState("TRANSFER_QR");
  const [amount, setAmount] = useState(
    fee?.expectedAmount != null ? String(fee.expectedAmount) : ""
  );
  const [notes, setNotes] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  if (!fee) {
    return null;
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrorMessage("");

    const numericAmount = Number(amount);
    if (!Number.isFinite(numericAmount) || numericAmount <= 0) {
      setErrorMessage("Ingresá un monto válido mayor a cero.");
      return;
    }

    setSubmitting(true);
    try {
      await payMerchantFee(fee.merchantId, {
        billingPeriod: fee.billingPeriod,
        amount: numericAmount,
        paymentMethod,
        notes,
      });
      onSuccess();
    } catch (err) {
      setErrorMessage(
        err?.detail || "No pudimos registrar el cobro de la cuota."
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-neutral-700/50 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="fee-modal-title"
    >
      <div className="w-full max-w-md bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden">
        <div className="flex items-center justify-between px-6 py-4 border-b border-neutral-100">
          <div>
            <h3
              id="fee-modal-title"
              className="font-heading text-lg font-bold text-neutral-700"
            >
              Cobrar cuota mensual
            </h3>
            <p className="text-xs text-neutral-400 mt-0.5">
              {fee.merchantDisplayName} · {formatPeriodLabel(fee.billingPeriod)}
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="p-1.5 rounded-lg text-neutral-400 hover:bg-neutral-100 cursor-pointer"
            aria-label="Cerrar modal"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-5">
          {errorMessage && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-xl border border-accent-red-200 bg-accent-red-100/40 px-3.5 py-2.5 text-xs text-accent-red-600"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-accent-red-400" />
              <span>{errorMessage}</span>
            </div>
          )}

          <div>
            <span className="block text-xs font-semibold text-neutral-500 mb-2">
              Método de pago
            </span>
            <div className="grid grid-cols-2 gap-3">
              <button
                type="button"
                onClick={() => setPaymentMethod("TRANSFER_QR")}
                className={`flex items-center justify-center gap-2 px-3 py-2.5 rounded-xl border text-sm font-semibold transition-all cursor-pointer ${
                  paymentMethod === "TRANSFER_QR"
                    ? "border-primary-400 bg-primary-100/50 text-primary-600"
                    : "border-neutral-200 bg-white text-neutral-500 hover:bg-neutral-100/50"
                }`}
              >
                <Smartphone className="w-4 h-4" />
                Transfer / QR
              </button>
              <button
                type="button"
                onClick={() => setPaymentMethod("CASH")}
                className={`flex items-center justify-center gap-2 px-3 py-2.5 rounded-xl border text-sm font-semibold transition-all cursor-pointer ${
                  paymentMethod === "CASH"
                    ? "border-primary-400 bg-primary-100/50 text-primary-600"
                    : "border-neutral-200 bg-white text-neutral-500 hover:bg-neutral-100/50"
                }`}
              >
                <Banknote className="w-4 h-4" />
                Efectivo
              </button>
            </div>
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="fee-amount"
              className="block text-xs font-semibold text-neutral-500"
            >
              Monto a cobrar (ARS) · Esperado: {formatArs(fee.expectedAmount)}
            </label>
            <input
              id="fee-amount"
              type="number"
              step="0.01"
              min="0.01"
              required
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
              disabled={submitting}
              className="w-full px-3.5 py-2.5 text-sm rounded-xl border border-neutral-200 text-neutral-700 focus:outline-none focus:border-primary-400 focus:ring-1 focus:ring-primary-400"
            />
          </div>

          <div className="space-y-1.5">
            <label
              htmlFor="fee-notes"
              className="block text-xs font-semibold text-neutral-500"
            >
              Nota / comprobante (opcional)
            </label>
            <textarea
              id="fee-notes"
              rows={2}
              maxLength={500}
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              disabled={submitting}
              placeholder="Ej: Transferencia recibida #4821"
              className="w-full px-3.5 py-2 text-sm rounded-xl border border-neutral-200 text-neutral-700 placeholder:text-neutral-300 focus:outline-none focus:border-primary-400 focus:ring-1 focus:ring-primary-400 resize-none"
            />
          </div>

          <div className="flex items-center justify-end gap-2.5 pt-2">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="px-4 py-2 rounded-xl border border-neutral-200 text-sm font-semibold text-neutral-500 hover:bg-neutral-100/70 cursor-pointer"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="px-4 py-2 rounded-xl bg-primary-400 hover:bg-primary-500 text-white text-sm font-semibold transition-colors cursor-pointer inline-flex items-center gap-2 disabled:opacity-70"
            >
              {submitting && <Loader2 className="w-4 h-4 animate-spin" />}
              Confirmar cobro
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
