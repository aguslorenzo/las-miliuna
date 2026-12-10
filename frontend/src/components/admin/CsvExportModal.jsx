import { useEffect, useState } from "react";
import { X, Download, Loader2, AlertCircle } from "lucide-react";

export function CsvExportModal({ open, merchants, onClose, onDownload }) {
  const [selectedMerchantId, setSelectedMerchantId] = useState("");
  const [downloading, setDownloading] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (open) {
      setSelectedMerchantId(merchants[0]?.merchantId || "");
      setError("");
      setDownloading(false);
    }
  }, [open, merchants]);

  if (!open) {
    return null;
  }

  const handleConfirm = async (e) => {
    e.preventDefault();
    if (!selectedMerchantId || downloading) return;
    setDownloading(true);
    setError("");
    try {
      await onDownload(selectedMerchantId);
      onClose();
    } catch (err) {
      setError(err?.detail || "No pudimos descargar el archivo CSV.");
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="csv-export-modal-title"
        className="w-full max-w-md bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden"
      >
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Download className="w-4 h-4" />
            <h2 id="csv-export-modal-title" className="font-heading text-base font-bold">
              Descargar Catálogo (CSV)
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-primary-500 transition-colors cursor-pointer"
            aria-label="Cerrar modal"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleConfirm} className="p-6 space-y-4">
          <p className="text-xs text-neutral-500 leading-relaxed">
            La exportación CSV se genera por emprendedor en formato UTF-8 compatible con Excel
            (solo productos activos). Elegí la marca que querés descargar:
          </p>

          {error && (
            <div
              role="alert"
              className="flex items-start gap-2 p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-600 text-xs"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Emprendedor *
            </label>
            <select
              value={selectedMerchantId}
              onChange={(e) => setSelectedMerchantId(e.target.value)}
              required
              className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
            >
              <option value="">Seleccioná un emprendedor</option>
              {merchants.map((m) => (
                <option key={m.merchantId} value={m.merchantId}>
                  {m.brandName} ({m.skuPrefix})
                </option>
              ))}
            </select>
          </div>

          <div className="flex items-center justify-end gap-2.5 pt-2">
            <button
              type="button"
              onClick={onClose}
              disabled={downloading}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={!selectedMerchantId || downloading}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-60 cursor-pointer"
            >
              {downloading ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <Download className="w-4 h-4" />
              )}
              Descargar CSV
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
