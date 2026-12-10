import { useCallback, useEffect, useState } from "react";
import {
  Truck,
  Plus,
  Pencil,
  PowerOff,
  RotateCcw,
  Search,
  RefreshCw,
  Loader2,
  AlertCircle,
  CheckCircle2,
  MapPin,
} from "lucide-react";
import {
  listAdminShippingZones,
  updateAdminShippingZone,
  deactivateAdminShippingZone,
} from "../../api/adminApi";
import { estimateShipping } from "../../api/publicApi";
import { formatArs } from "../../utils/formatters";
import { ShippingZoneFormModal } from "../../components/admin/ShippingZoneFormModal";
import { ConfirmDialog } from "../../components/admin/ConfirmDialog";

export function AdminShippingZones() {
  const [zones, setZones] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [toast, setToast] = useState("");

  // Zip code estimator tester
  const [testZip, setTestZip] = useState("");
  const [testingZip, setTestingZip] = useState(false);
  const [estimateResult, setEstimateResult] = useState(null);
  const [estimateError, setEstimateError] = useState("");

  // Modals & row mutations
  const [formOpen, setFormOpen] = useState(false);
  const [editingZone, setEditingZone] = useState(null);
  const [zoneToDeactivate, setZoneToDeactivate] = useState(null);
  const [mutatingId, setMutatingId] = useState(null);

  const showToast = (msg) => {
    setToast(msg);
    setTimeout(() => {
      setToast((curr) => (curr === msg ? "" : curr));
    }, 3500);
  };

  const loadZones = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await listAdminShippingZones();
      setZones(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.detail || "No pudimos cargar las zonas de envío.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadZones();
  }, [loadZones]);

  const handleTestZip = async (e) => {
    e.preventDefault();
    const cleaned = testZip.trim();
    if (!cleaned || testingZip) return;

    setTestingZip(true);
    setEstimateError("");
    setEstimateResult(null);
    try {
      const result = await estimateShipping(cleaned);
      setEstimateResult(result);
    } catch (err) {
      setEstimateError(err?.detail || "No pudimos cotizar ese código postal.");
    } finally {
      setTestingZip(false);
    }
  };

  const handleConfirmDeactivate = async () => {
    if (!zoneToDeactivate) return;
    setMutatingId(zoneToDeactivate.id);
    setError("");
    try {
      await deactivateAdminShippingZone(zoneToDeactivate.id);
      showToast(`Zona "${zoneToDeactivate.name}" desactivada.`);
      setZoneToDeactivate(null);
      loadZones();
    } catch (err) {
      setError(err?.detail || "No pudimos desactivar la zona de envío.");
      setZoneToDeactivate(null);
    } finally {
      setMutatingId(null);
    }
  };

  const handleReactivate = async (zone) => {
    setMutatingId(zone.id);
    setError("");
    try {
      await updateAdminShippingZone(zone.id, { isActive: true });
      showToast(`Zona "${zone.name}" reactivada.`);
      loadZones();
    } catch (err) {
      setError(err?.detail || "No pudimos reactivar la zona de envío.");
    } finally {
      setMutatingId(null);
    }
  };

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700 flex items-center gap-2">
            <Truck className="w-6 h-6 text-primary-500" />
            Zonas de Envío
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Configurá tarifas estimadas por código postal, prefijos o rangos para el checkout público.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={loadZones}
            disabled={loading}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? "animate-spin" : ""}`} />
            Actualizar
          </button>

          <button
            type="button"
            onClick={() => {
              setEditingZone(null);
              setFormOpen(true);
            }}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 transition-colors cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Nueva Zona
          </button>
        </div>
      </div>

      {/* Live Zip Code Tester */}
      <section className="bg-white rounded-2xl border border-neutral-100 shadow-2xs p-4 sm:p-5 space-y-3">
        <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-3">
          <div>
            <h2 className="text-sm font-bold text-neutral-700 flex items-center gap-1.5">
              <MapPin className="w-4 h-4 text-primary-500" />
              Probar código postal
            </h2>
            <p className="text-xs text-neutral-400">
              Verificá al instante qué zona activa y qué tarifa aplica para cualquier código postal.
            </p>
          </div>

          <form onSubmit={handleTestZip} className="flex items-center gap-2 w-full md:w-auto">
            <div className="relative flex-1 md:w-52">
              <Search className="w-3.5 h-3.5 text-neutral-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={testZip}
                onChange={(e) => setTestZip(e.target.value)}
                placeholder="Ej. 7000 o B7000"
                className="w-full pl-8 pr-3 py-2 text-xs sm:text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>
            <button
              type="submit"
              disabled={!testZip.trim() || testingZip}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-50 transition-colors cursor-pointer shrink-0"
            >
              {testingZip ? <Loader2 className="w-3.5 h-3.5 animate-spin" /> : null}
              Probar CP
            </button>
          </form>
        </div>

        {estimateError && (
          <div
            role="alert"
            className="p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{estimateError}</span>
          </div>
        )}

        {estimateResult && (
          <div
            className={`p-3.5 rounded-xl border text-xs flex flex-col sm:flex-row sm:items-center sm:justify-between gap-2 ${
              estimateResult.matched
                ? "bg-accent-green-100/70 border-accent-green-200 text-accent-green-800"
                : "bg-accent-yellow-100/70 border-accent-yellow-300 text-accent-yellow-800"
            }`}
          >
            <div className="space-y-0.5">
              <p className="font-bold">
                CP {estimateResult.zipCode}:{" "}
                {estimateResult.matched
                  ? `Matcheó zona "${estimateResult.zoneName}"`
                  : "Sin zona coincidente"}
              </p>
              <p className="opacity-90">{estimateResult.label}</p>
            </div>
            {estimateResult.matched && (
              <span className="font-heading text-lg font-bold shrink-0">
                {formatArs(estimateResult.estimatedCost)}
              </span>
            )}
          </div>
        )}
      </section>

      {toast && (
        <div className="px-4 py-2.5 rounded-xl bg-accent-green-100 border border-accent-green-200 text-accent-green-800 text-xs font-semibold flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 text-accent-green-600 shrink-0" />
          <span>{toast}</span>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="p-4 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
        >
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Zones table */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-2xs overflow-hidden">
        {loading && zones.length === 0 ? (
          <div className="py-16 flex flex-col items-center justify-center text-neutral-400 gap-2">
            <Loader2 className="w-6 h-6 animate-spin text-primary-400" />
            <span className="text-xs">Cargando zonas de envío...</span>
          </div>
        ) : zones.length === 0 ? (
          <div className="py-16 text-center text-neutral-400 space-y-2">
            <p className="text-sm font-semibold text-neutral-600">
              Todavía no hay zonas de envío configuradas
            </p>
            <p className="text-xs">
              Creá tu primera zona para que el checkout estime costos automáticamente por código postal.
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-neutral-50/80 text-neutral-500 border-b border-neutral-100">
                <tr>
                  <th className="px-4 py-3 font-bold">Nombre</th>
                  <th className="px-4 py-3 font-bold">Patrones CP</th>
                  <th className="px-4 py-3 font-bold text-right">Precio ARS</th>
                  <th className="px-4 py-3 font-bold text-center">Prioridad</th>
                  <th className="px-4 py-3 font-bold">Estado</th>
                  <th className="px-4 py-3 font-bold text-right">Acciones</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-neutral-100">
                {zones.map((zone) => {
                  const busy = mutatingId === zone.id;
                  return (
                    <tr
                      key={zone.id}
                      className={`transition-colors ${
                        zone.isActive
                          ? "hover:bg-neutral-50/70"
                          : "bg-neutral-50/60 opacity-60 hover:opacity-85"
                      }`}
                    >
                      <td className="px-4 py-3 font-bold text-neutral-800">{zone.name}</td>
                      <td className="px-4 py-3 font-mono text-neutral-600">
                        {zone.zipCodePatterns}
                      </td>
                      <td className="px-4 py-3 text-right font-bold text-neutral-800 whitespace-nowrap">
                        {formatArs(zone.price)}
                      </td>
                      <td className="px-4 py-3 text-center font-mono font-semibold text-neutral-600">
                        {zone.priority}
                      </td>
                      <td className="px-4 py-3 whitespace-nowrap">
                        <span
                          className={`inline-block px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${
                            zone.isActive
                              ? "bg-accent-green-100 text-accent-green-700 border-accent-green-200"
                              : "bg-neutral-100 text-neutral-500 border-neutral-200"
                          }`}
                        >
                          {zone.isActive ? "Activa" : "Inactiva"}
                        </span>
                      </td>
                      <td className="px-4 py-3 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => {
                              setEditingZone(zone);
                              setFormOpen(true);
                            }}
                            className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
                          >
                            <Pencil className="w-3.5 h-3.5" />
                            Editar
                          </button>

                          {zone.isActive ? (
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => setZoneToDeactivate(zone)}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-accent-red-600 bg-accent-red-100/70 hover:bg-accent-red-100 cursor-pointer"
                            >
                              <PowerOff className="w-3.5 h-3.5" />
                              Desactivar
                            </button>
                          ) : (
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => handleReactivate(zone)}
                              className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-bold text-accent-green-700 bg-accent-green-100 hover:bg-accent-green-200/70 cursor-pointer"
                            >
                              {busy ? (
                                <Loader2 className="w-3.5 h-3.5 animate-spin" />
                              ) : (
                                <RotateCcw className="w-3.5 h-3.5" />
                              )}
                              Reactivar
                            </button>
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
      </div>

      {/* Modals */}
      <ShippingZoneFormModal
        open={formOpen}
        zone={editingZone}
        onClose={() => {
          setFormOpen(false);
          setEditingZone(null);
        }}
        onSaved={() => {
          showToast(
            editingZone
              ? "Zona de envío actualizada."
              : "Zona de envío creada correctamente."
          );
          loadZones();
        }}
      />

      <ConfirmDialog
        open={Boolean(zoneToDeactivate)}
        title="Desactivar zona de envío"
        description={
          zoneToDeactivate
            ? `¿Querés desactivar la zona "${zoneToDeactivate.name}"? Dejará de cotizarse en el checkout público, pero podrás reactivarla en cualquier momento.`
            : ""
        }
        confirmLabel="Desactivar zona"
        tone="danger"
        loading={Boolean(mutatingId)}
        onConfirm={handleConfirmDeactivate}
        onCancel={() => setZoneToDeactivate(null)}
      />
    </div>
  );
}
