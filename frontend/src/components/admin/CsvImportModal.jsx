import { useEffect, useState } from "react";
import {
  X,
  Upload,
  Loader2,
  AlertCircle,
  CheckCircle2,
  FileSpreadsheet,
} from "lucide-react";
import { importMerchantCatalogCsv } from "../../api/adminApi";

export function CsvImportModal({
  open,
  merchants,
  defaultMerchantId,
  onClose,
  onImportSuccess,
}) {
  const [merchantId, setMerchantId] = useState("");
  const [file, setFile] = useState(null);
  const [fileInputKey, setFileInputKey] = useState(0);
  const [overwriteMode, setOverwriteMode] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [summary, setSummary] = useState(null);
  const [errorMessage, setErrorMessage] = useState("");
  const [rowErrors, setRowErrors] = useState([]);

  const resetFormState = (nextMerchantId) => {
    if (nextMerchantId !== undefined) {
      setMerchantId(nextMerchantId);
    }
    setFile(null);
    setFileInputKey((k) => k + 1);
    setOverwriteMode(false);
    setUploading(false);
    setSummary(null);
    setErrorMessage("");
    setRowErrors([]);
  };

  useEffect(() => {
    if (open) {
      resetFormState(defaultMerchantId || merchants[0]?.merchantId || "");
    }
  }, [open, defaultMerchantId, merchants]);

  if (!open) {
    return null;
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!merchantId || !file || uploading) return;

    setUploading(true);
    setSummary(null);
    setErrorMessage("");
    setRowErrors([]);

    try {
      const result = await importMerchantCatalogCsv(merchantId, file, overwriteMode);
      setFile(null);
      setFileInputKey((k) => k + 1);
      setSummary(result);
      onImportSuccess?.();
    } catch (err) {
      setErrorMessage(err?.detail || "No pudimos importar el archivo CSV.");
      if (Array.isArray(err?.rowErrors) && err.rowErrors.length > 0) {
        setRowErrors(err.rowErrors);
      }
    } finally {
      setUploading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="csv-import-modal-title"
        className="w-full max-w-2xl bg-white rounded-2xl shadow-xl border border-neutral-100 max-h-[92vh] flex flex-col overflow-hidden"
      >
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Upload className="w-4 h-4" />
            <h2 id="csv-import-modal-title" className="font-heading text-base font-bold">
              Cargar Catálogo (CSV)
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

        {summary ? (
          <div className="p-6 space-y-5 overflow-y-auto">
            <div className="p-5 rounded-2xl bg-accent-green-100/70 border border-accent-green-200 text-accent-green-800 space-y-3">
              <div className="flex items-center gap-2.5 font-bold text-base">
                <CheckCircle2 className="w-5 h-5 text-accent-green-600 shrink-0" />
                <span>
                  Importación completada ({summary.totalProcessedRows} filas procesadas)
                </span>
              </div>
              <div className="grid grid-cols-2 gap-3 text-xs pt-1">
                <div className="bg-white/90 rounded-xl px-4 py-3 border border-accent-green-200/60">
                  <span className="text-neutral-500 block">Productos creados</span>
                  <strong className="text-xl text-neutral-800">{summary.createdCount}</strong>
                </div>
                <div className="bg-white/90 rounded-xl px-4 py-3 border border-accent-green-200/60">
                  <span className="text-neutral-500 block">Productos actualizados</span>
                  <strong className="text-xl text-neutral-800">{summary.updatedCount}</strong>
                </div>
              </div>
              <p className="text-xs text-accent-green-700">
                El listado del catálogo se actualizó automáticamente. El archivo fue limpiado para evitar una doble carga accidental.
              </p>
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-neutral-100">
              <button
                type="button"
                onClick={() => resetFormState()}
                className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 transition-colors cursor-pointer"
              >
                Cargar otro archivo
              </button>
              <button
                type="button"
                onClick={onClose}
                className="inline-flex items-center gap-1.5 px-5 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 transition-colors cursor-pointer"
              >
                <CheckCircle2 className="w-4 h-4" />
                Listo
              </button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="p-6 space-y-4 overflow-y-auto">
          {/* Format note */}
          <div className="p-3.5 rounded-xl bg-secondary-purple-100/50 border border-neutral-200/70 text-xs text-neutral-600 space-y-1">
            <div className="flex items-center gap-1.5 font-bold text-neutral-700">
              <FileSpreadsheet className="w-4 h-4 text-primary-500" />
              Formato esperado del CSV
            </div>
            <p className="leading-relaxed">
              Columnas obligatorias:{" "}
              <strong>Código</strong>, <strong>Detalle</strong>,{" "}
              <strong>Cantidad</strong> y <strong>Precio Unitario</strong>. Columna opcional:{" "}
              <strong>Categoría</strong>. Acepta delimitador coma o punto y coma y precios en
              formato argentino (ej. <code>$12.500,00</code>). La carga es{" "}
              <strong>todo-o-nada</strong>: si alguna fila tiene error, no se modifica nada.
            </p>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Emprendedor destino *
              </label>
              <select
                value={merchantId}
                onChange={(e) => setMerchantId(e.target.value)}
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

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Archivo .csv *
              </label>
              <input
                key={fileInputKey}
                type="file"
                accept=".csv,text/csv"
                onChange={(e) => {
                  setFile(e.target.files?.[0] || null);
                  setSummary(null);
                  setErrorMessage("");
                  setRowErrors([]);
                }}
                required
                className="w-full text-xs text-neutral-600 file:mr-3 file:py-2 file:px-3 file:rounded-xl file:border-0 file:text-xs file:font-semibold file:bg-primary-100 file:text-primary-600 hover:file:bg-primary-200/70 cursor-pointer"
              />
            </div>
          </div>

          {/* overwriteMode toggle */}
          <div className="space-y-2">
            <span className="block text-xs font-semibold text-neutral-600">
              Modo de actualización de stock para SKUs existentes
            </span>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <label
                className={`p-3 rounded-xl border cursor-pointer transition-colors ${
                  !overwriteMode
                    ? "border-primary-400 bg-primary-50/40"
                    : "border-neutral-200 hover:bg-neutral-50"
                }`}
              >
                <div className="flex items-center gap-2">
                  <input
                    type="radio"
                    name="overwriteMode"
                    checked={!overwriteMode}
                    onChange={() => setOverwriteMode(false)}
                    className="accent-primary-400"
                  />
                  <span className="text-xs font-bold text-neutral-700">
                    Reposición (sumar stock)
                  </span>
                </div>
                <p className="text-[11px] text-neutral-500 mt-1 pl-5">
                  Suma la cantidad del CSV al stock actual de los productos existentes.
                </p>
              </label>

              <label
                className={`p-3 rounded-xl border cursor-pointer transition-colors ${
                  overwriteMode
                    ? "border-primary-400 bg-primary-50/40"
                    : "border-neutral-200 hover:bg-neutral-50"
                }`}
              >
                <div className="flex items-center gap-2">
                  <input
                    type="radio"
                    name="overwriteMode"
                    checked={overwriteMode}
                    onChange={() => setOverwriteMode(true)}
                    className="accent-primary-400"
                  />
                  <span className="text-xs font-bold text-neutral-700">
                    Sobreescritura (reemplazar stock)
                  </span>
                </div>
                <p className="text-[11px] text-neutral-500 mt-1 pl-5">
                  Reemplaza el stock disponible actual por el número exacto del CSV.
                </p>
              </label>
            </div>
          </div>

          {/* Error & rowErrors table */}
          {errorMessage && (
            <div
              role="alert"
              className="p-4 rounded-xl bg-accent-red-100/80 border border-accent-red-200 text-accent-red-700 space-y-3"
            >
              <div className="flex items-start gap-2 text-xs font-semibold">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <span>{errorMessage}</span>
              </div>

              {rowErrors.length > 0 && (
                <div className="max-h-56 overflow-y-auto rounded-lg border border-accent-red-200 bg-white">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-accent-red-100/50 text-accent-red-700 sticky top-0">
                      <tr>
                        <th className="px-3 py-2 font-bold">Fila</th>
                        <th className="px-3 py-2 font-bold">Columna</th>
                        <th className="px-3 py-2 font-bold">Valor</th>
                        <th className="px-3 py-2 font-bold">Motivo</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-neutral-100 text-neutral-700">
                      {rowErrors.map((err, idx) => (
                        <tr key={`${err.row}-${err.column}-${idx}`}>
                          <td className="px-3 py-1.5 font-mono font-semibold">{err.row}</td>
                          <td className="px-3 py-1.5">{err.column}</td>
                          <td className="px-3 py-1.5 font-mono text-neutral-500 max-w-[120px] truncate">
                            {err.value || "—"}
                          </td>
                          <td className="px-3 py-1.5 text-accent-red-600">{err.message}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          )}

          <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-neutral-100">
            <button
              type="button"
              onClick={onClose}
              disabled={uploading}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
            >
              Cerrar
            </button>
            <button
              type="submit"
              disabled={!merchantId || !file || uploading}
              className="inline-flex items-center gap-2 px-5 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-60 cursor-pointer"
            >
              {uploading ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <Upload className="w-4 h-4" />
              )}
              {uploading ? "Importando..." : "Subir y procesar CSV"}
            </button>
          </div>
          </form>
        )}
      </div>
    </div>
  );
}
