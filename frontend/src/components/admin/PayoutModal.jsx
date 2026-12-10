import { useEffect, useState } from "react";
import { X, Wallet, Loader2, AlertCircle, CheckCircle2 } from "lucide-react";
import { registerMerchantPayout } from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { generateIdempotencyKey } from "../../utils/dateAr";

const PAYMENT_METHODS = ["Transferencia", "Efectivo", "Otro"];

export function PayoutModal({ open, merchant, onClose, onSuccess }) {
  const [amount, setAmount] = useState("");
  const [paymentChannel, setPaymentChannel] = useState("Transferencia");
  const [notes, setNotes] = useState("");
  const [idempotencyKey, setIdempotencyKey] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  const maxBalance = Number(merchant?.currentBalance ?? 0);

  useEffect(() => {
    if (open && merchant) {
      setAmount("");
      setPaymentChannel("Transferencia");
      setNotes("");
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

  const handleFillFullBalance = () => {
    const formatted = maxBalance.toFixed(2);
    setAmount(formatted);
    setIdempotencyKey(generateIdempotencyKey());
    setError("");
  };

  const numericAmount = Number(amount);
  const isAmountValid =
    amount !== "" &&
    Number.isFinite(numericAmount) &&
    numericAmount > 0 &&
    numericAmount <= maxBalance + 0.0001;

  const remainingBalance = isAmountValid
    ? Math.max(0, maxBalance - numericAmount)
    : maxBalance;

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!isAmountValid || submitting) return;

    setSubmitting(true);
    setError("");

    const trimmedNote = notes.trim();
    const composedNotes = trimmedNote
      ? `[${paymentChannel}] ${trimmedNote}`
      : `[${paymentChannel}]`;

    try {
      await registerMerchantPayout(merchant.merchantId, {
        amount: Number(numericAmount.toFixed(2)),
        notes: composedNotes,
        idempotencyKey,
      });
      onSuccess?.();
      onClose?.();
    } catch (err) {
      setError(err?.detail || "No pudimos registrar la liquidación.");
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
        aria-labelledby="payout-modal-title"
        className="w-full max-w-md bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden"
      >
        <div className="px-5 py-4 bg-primary-400 text-white flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <Wallet className="w-4 h-4 shrink-0" />
            <h2 id="payout-modal-title" className="font-heading text-base font-bold truncate">
              Registrar Pago / Liquidación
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
              <strong className="font-heading text-base text-primary-600">
                {formatArs(maxBalance)}
              </strong>
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1">
              <label className="text-xs font-semibold text-neutral-600">
                Monto a liquidar (ARS) *
              </label>
              <button
                type="button"
                onClick={handleFillFullBalance}
                className="text-[11px] font-bold text-primary-500 hover:text-primary-600 cursor-pointer"
              >
                Liquidar saldo total
              </button>
            </div>
            <input
              type="number"
              step="0.01"
              min="0.01"
              max={maxBalance.toFixed(2)}
              value={amount}
              onChange={(e) => handleAmountChange(e.target.value)}
              required
              placeholder="0.00"
              className="w-full px-3.5 py-2.5 text-sm font-semibold rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
            {amount !== "" && numericAmount > maxBalance + 0.0001 && (
              <p className="text-[11px] text-accent-red-600 mt-1">
                El monto no puede superar el saldo pendiente ({formatArs(maxBalance)}).
              </p>
            )}
            {isAmountValid && (
              <p className="text-[11px] text-neutral-400 mt-1">
                Saldo restante tras el pago:{" "}
                <strong className="text-neutral-700">{formatArs(remainingBalance)}</strong>
              </p>
            )}
          </div>

          <div>
            <span className="block text-xs font-semibold text-neutral-600 mb-1.5">
              Medio de pago
            </span>
            <div className="grid grid-cols-3 gap-2">
              {PAYMENT_METHODS.map((pm) => (
                <button
                  key={pm}
                  type="button"
                  onClick={() => setPaymentChannel(pm)}
                  className={`py-2 px-2 rounded-xl text-xs font-semibold border transition-colors cursor-pointer ${
                    paymentChannel === pm
                      ? "border-primary-400 bg-primary-100/50 text-primary-600"
                      : "border-neutral-200 text-neutral-500 hover:bg-neutral-50"
                  }`}
                >
                  {pm}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Nota / Comprobante (opcional)
            </label>
            <input
              type="text"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              maxLength={450}
              placeholder="Ej. Comprobante #4829 - Liquidación quincenal"
              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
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
              disabled={!isAmountValid || submitting}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-50 cursor-pointer"
            >
              {submitting ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <CheckCircle2 className="w-3.5 h-3.5" />
              )}
              {submitting ? "Registrando..." : "Confirmar liquidación"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
