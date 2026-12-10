import { useEffect, useState } from "react";
import { X, Truck, Loader2, AlertCircle, Info, CheckCircle2 } from "lucide-react";
import { createAdminShippingZone, updateAdminShippingZone } from "../../api/adminApi";

export function ShippingZoneFormModal({ open, zone, onClose, onSaved }) {
  const isEditing = Boolean(zone?.id);

  const [name, setName] = useState("");
  const [zipCodePatterns, setZipCodePatterns] = useState("");
  const [price, setPrice] = useState("");
  const [priority, setPriority] = useState("0");
  const [isActive, setIsActive] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (open) {
      if (zone) {
        setName(zone.name || "");
        setZipCodePatterns(zone.zipCodePatterns || "");
        setPrice(zone.price !== undefined && zone.price !== null ? String(zone.price) : "");
        setPriority(
          zone.priority !== undefined && zone.priority !== null ? String(zone.priority) : "0"
        );
        setIsActive(Boolean(zone.isActive));
      } else {
        setName("");
        setZipCodePatterns("");
        setPrice("");
        setPriority("0");
        setIsActive(true);
      }
      setSubmitting(false);
      setError("");
    }
  }, [open, zone]);

  if (!open) {
    return null;
  }

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;

    const numericPrice = Number(price);
    const numericPriority = Number(priority);

    if (!name.trim()) {
      setError("El nombre de la zona es obligatorio.");
      return;
    }
    if (!zipCodePatterns.trim()) {
      setError("Debés ingresar al menos un patrón de código postal.");
      return;
    }
    if (price === "" || !Number.isFinite(numericPrice) || numericPrice < 0) {
      setError("Ingresá un precio estimado válido mayor o igual a 0.");
      return;
    }
    if (!Number.isInteger(numericPriority)) {
      setError("La prioridad debe ser un número entero.");
      return;
    }

    setSubmitting(true);
    setError("");

    const payload = {
      name: name.trim(),
      zipCodePatterns: zipCodePatterns.trim(),
      price: Number(numericPrice.toFixed(2)),
      priority: numericPriority,
      isActive,
    };

    try {
      if (isEditing) {
        await updateAdminShippingZone(zone.id, payload);
      } else {
        await createAdminShippingZone(payload);
      }
      onSaved?.();
      onClose?.();
    } catch (err) {
      setError(err?.detail || "No pudimos guardar la zona de envío.");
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
        aria-labelledby="shipping-zone-modal-title"
        className="w-full max-w-lg bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden"
      >
        <div className="px-5 py-4 bg-primary-400 text-white flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <Truck className="w-4 h-4 shrink-0" />
            <h2 id="shipping-zone-modal-title" className="font-heading text-base font-bold truncate">
              {isEditing ? "Editar Zona de Envío" : "Nueva Zona de Envío"}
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
          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Nombre de la zona *
            </label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              maxLength={120}
              required
              placeholder="Ej. Tandil Centro, Provincia de Buenos Aires, Resto del país..."
              className="w-full px-3.5 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
          </div>

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Patrones de código postal (separados por coma) *
            </label>
            <input
              type="text"
              value={zipCodePatterns}
              onChange={(e) => setZipCodePatterns(e.target.value)}
              required
              placeholder="Ej. 7000, 7000-7099, 70*, *"
              className="w-full px-3.5 py-2 text-sm font-mono rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
            <div className="mt-2 p-3 rounded-xl bg-secondary-purple-100/50 border border-neutral-200/70 text-[11px] text-neutral-600 space-y-1">
              <div className="flex items-center gap-1.5 font-bold text-neutral-700">
                <Info className="w-3.5 h-3.5 text-primary-500 shrink-0" />
                Guía de sintaxis y desempate
              </div>
              <p className="leading-relaxed">
                Usá códigos exactos (<code>7000</code>), rangos (<code>7000-7099</code>), prefijos (
                <code>70*</code>) o comodín general (<code>*</code>) separados por coma. Si un CP
                coincide con más de una zona, <strong>mayor prioridad gana primero</strong> (y a
                igual prioridad gana el patrón más específico).
              </p>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Precio estimado (ARS) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                value={price}
                onChange={(e) => setPrice(e.target.value)}
                required
                placeholder="3500"
                className="w-full px-3.5 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Prioridad (mayor = gana primero)
              </label>
              <input
                type="number"
                step="1"
                value={priority}
                onChange={(e) => setPriority(e.target.value)}
                placeholder="0"
                className="w-full px-3.5 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>
          </div>

          <label className="flex items-center gap-2 text-xs font-semibold text-neutral-700 cursor-pointer">
            <input
              type="checkbox"
              checked={isActive}
              onChange={(e) => setIsActive(e.target.checked)}
              className="accent-primary-400 rounded"
            />
            <span>Zona activa (disponible para cotización en checkout público)</span>
          </label>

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
              disabled={submitting}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-50 cursor-pointer"
            >
              {submitting ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : (
                <CheckCircle2 className="w-3.5 h-3.5" />
              )}
              {submitting ? "Guardando..." : isEditing ? "Guardar cambios" : "Crear zona"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
