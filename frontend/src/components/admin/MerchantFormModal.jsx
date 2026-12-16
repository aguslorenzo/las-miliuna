import { useEffect, useState } from "react";
import { X, Loader2, AlertCircle, Lock, Globe } from "lucide-react";
import { createAdminMerchant, updateAdminMerchant } from "../../api/adminApi";
import { uploadImageToCloudinary } from "../../api/cloudinaryUpload";
import { ImageUploadField } from "./ImageUploadField";

function buildInitialForm(merchant) {
  if (merchant) {
    return {
      brandName: merchant.brandName || "",
      skuPrefix: merchant.skuPrefix || "",
      commissionPercentage:
        merchant.commissionPercentage != null ? String(merchant.commissionPercentage) : "0",
      monthlySpaceFee:
        merchant.monthlySpaceFee != null ? String(merchant.monthlySpaceFee) : "0",
      feeDueDay: merchant.feeDueDay != null ? String(merchant.feeDueDay) : "",
      contactPhone: merchant.contactPhone || "",
      contactEmail: merchant.contactEmail || "",
      notes: merchant.notes || "",
      isActive: Boolean(merchant.isActive),
      publicBio: merchant.publicBio || "",
      coverImageUrl: merchant.coverImageUrl || "",
      location: merchant.location || "",
      instagramHandle: merchant.instagramHandle || "",
    };
  }
  return {
    brandName: "",
    skuPrefix: "",
    commissionPercentage: "0",
    monthlySpaceFee: "0",
    feeDueDay: "10",
    contactPhone: "",
    contactEmail: "",
    notes: "",
    isActive: true,
    publicBio: "",
    coverImageUrl: "",
    location: "",
    instagramHandle: "",
  };
}

export function MerchantFormModal({ open, merchant, onClose, onSaved }) {
  const isEdit = Boolean(merchant);
  const [form, setForm] = useState(() => buildInitialForm(merchant));
  const [pendingCoverFile, setPendingCoverFile] = useState(null);
  const [uploadingCover, setUploadingCover] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (open) {
      setForm(buildInitialForm(merchant));
      setPendingCoverFile(null);
      setUploadingCover(false);
      setError("");
      setFieldErrors({});
    }
  }, [open, merchant]);

  if (!open) {
    return null;
  }

  const handleCoverFileSelect = (file) => {
    setError("");
    setPendingCoverFile(file);
  };

  const handleManualCoverUrlChange = (urlValue) => {
    setError("");
    setPendingCoverFile(null);
    setForm((prev) => ({
      ...prev,
      coverImageUrl: urlValue,
    }));
  };

  const handleClearCover = () => {
    setError("");
    setPendingCoverFile(null);
    setForm((prev) => ({
      ...prev,
      coverImageUrl: "",
    }));
  };

  const handleChange = (e) => {
    const { name, value, type, checked } = e.target;
    setError("");
    setFieldErrors((prev) => {
      if (!prev[name]) return prev;
      const next = { ...prev };
      delete next[name];
      return next;
    });
    setForm((prev) => ({
      ...prev,
      [name]: type === "checkbox" ? checked : value,
    }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;

    const commissionNum = form.commissionPercentage === "" ? 0 : Number(form.commissionPercentage);
    const rentNum = form.monthlySpaceFee === "" ? 0 : Number(form.monthlySpaceFee);
    const dueDayNum = form.feeDueDay === "" ? null : Number(form.feeDueDay);

    if (!form.brandName.trim()) {
      setError("El nombre de marca es obligatorio.");
      return;
    }
    if (!form.skuPrefix.trim()) {
      setError("El prefijo SKU es obligatorio.");
      return;
    }
    if (Number.isNaN(commissionNum) || commissionNum < 0 || commissionNum > 100) {
      setError("La comisión debe estar entre 0% y 100%.");
      return;
    }
    if (Number.isNaN(rentNum) || rentNum < 0) {
      setError("El alquiler mensual debe ser mayor o igual a 0.");
      return;
    }
    if (
      dueDayNum !== null &&
      (Number.isNaN(dueDayNum) || !Number.isInteger(dueDayNum) || dueDayNum < 1 || dueDayNum > 31)
    ) {
      setError("El día de vencimiento debe estar entre 1 y 31.");
      return;
    }

    setSubmitting(true);
    setError("");
    setFieldErrors({});

    try {
      let resolvedCoverUrl = form.coverImageUrl.trim();
      if (pendingCoverFile) {
        setUploadingCover(true);
        try {
          const uploaded = await uploadImageToCloudinary(pendingCoverFile, "merchants");
          resolvedCoverUrl = uploaded.secureUrl;
          // Evitar resubir si falla la validación/guardado del emprendedor en el paso siguiente
          setForm((prev) => ({ ...prev, coverImageUrl: resolvedCoverUrl }));
          setPendingCoverFile(null);
        } finally {
          setUploadingCover(false);
        }
      }

      const payload = {
        brandName: form.brandName.trim(),
        skuPrefix: form.skuPrefix.trim(),
        commissionPercentage: commissionNum,
        monthlySpaceFee: rentNum,
        feeDueDay: dueDayNum,
        contactPhone: form.contactPhone.trim(),
        contactEmail: form.contactEmail.trim(),
        notes: form.notes.trim(),
        isActive: form.isActive,
        publicBio: form.publicBio.trim(),
        coverImageUrl: resolvedCoverUrl,
        location: form.location.trim(),
        instagramHandle: form.instagramHandle.trim(),
      };

      const saved = isEdit
        ? await updateAdminMerchant(merchant.merchantId, payload)
        : await createAdminMerchant(payload);
      onSaved(saved, isEdit);
      onClose();
    } catch (err) {
      setError(err?.detail || err?.message || "No pudimos guardar el emprendedor.");
      if (err?.errors && typeof err.errors === "object") {
        setFieldErrors(err.errors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="merchant-modal-title"
        className="w-full max-w-2xl bg-white rounded-2xl shadow-xl border border-neutral-100 max-h-[92vh] flex flex-col overflow-hidden"
      >
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between">
          <div>
            <h2 id="merchant-modal-title" className="font-heading text-base font-bold">
              {isEdit ? "Editar Emprendedor" : "Nuevo Emprendedor"}
            </h2>
            <p className="text-xs text-primary-100 mt-0.5">
              Administrá condiciones comerciales internas y el perfil público en /emprendedores.
            </p>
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

        <form onSubmit={handleSubmit} className="p-6 space-y-6 overflow-y-auto">
          {error && (
            <div
              role="alert"
              className="flex items-start gap-2.5 p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-600 text-xs"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <div className="space-y-1">
                <p className="font-semibold">{error}</p>
                {Object.keys(fieldErrors).length > 0 && (
                  <ul className="list-disc pl-4 space-y-0.5">
                    {Object.entries(fieldErrors).map(([field, msg]) => (
                      <li key={field}>
                        <strong>{field}:</strong> {msg}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          )}

          {/* Section 1: Commercial / Internal Data */}
          <div className="space-y-4">
            <div className="flex items-center gap-2 pb-2 border-b border-neutral-100">
              <Lock className="w-4 h-4 text-neutral-400" />
              <h3 className="font-heading text-sm font-bold text-neutral-700">
                Datos comerciales e internos
              </h3>
              <span className="text-[11px] text-neutral-400">
                (privados — no se muestran en la web)
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div className="sm:col-span-2">
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Nombre de marca *
                </label>
                <input
                  type="text"
                  name="brandName"
                  value={form.brandName}
                  onChange={handleChange}
                  required
                  maxLength={150}
                  placeholder="Ej. Alma Cerámica"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Prefijo SKU *
                </label>
                <input
                  type="text"
                  name="skuPrefix"
                  value={form.skuPrefix}
                  onChange={handleChange}
                  required
                  maxLength={20}
                  placeholder="Ej. ALM"
                  className="w-full px-3 py-2 text-sm font-mono uppercase rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Comisión (%)
                </label>
                <input
                  type="number"
                  name="commissionPercentage"
                  value={form.commissionPercentage}
                  onChange={handleChange}
                  min="0"
                  max="100"
                  step="0.01"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Alquiler mensual (ARS)
                </label>
                <input
                  type="number"
                  name="monthlySpaceFee"
                  value={form.monthlySpaceFee}
                  onChange={handleChange}
                  min="0"
                  step="0.01"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Día de vencimiento (1-31)
                </label>
                <input
                  type="number"
                  name="feeDueDay"
                  value={form.feeDueDay}
                  onChange={handleChange}
                  min="1"
                  max="31"
                  step="1"
                  placeholder="Ej. 10"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Teléfono / WhatsApp
                </label>
                <input
                  type="text"
                  name="contactPhone"
                  value={form.contactPhone}
                  onChange={handleChange}
                  maxLength={50}
                  placeholder="Ej. 2494 123456"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Email de contacto
                </label>
                <input
                  type="email"
                  name="contactEmail"
                  value={form.contactEmail}
                  onChange={handleChange}
                  maxLength={255}
                  placeholder="marca@ejemplo.com"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Notas internas privadas
              </label>
              <textarea
                name="notes"
                value={form.notes}
                onChange={handleChange}
                rows={2}
                placeholder="Acuerdos de espacio, CBU/alias, observaciones internas (nunca visibles para clientes)..."
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 resize-none"
              />
            </div>

            <label className="inline-flex items-center gap-2 cursor-pointer select-none">
              <input
                type="checkbox"
                name="isActive"
                checked={form.isActive}
                onChange={handleChange}
                className="w-4 h-4 rounded accent-primary-400 cursor-pointer"
              />
              <span className="text-xs font-semibold text-neutral-600">
                Emprendedor activo en la tienda
              </span>
            </label>
          </div>

          {/* Section 2: Public Profile */}
          <div className="space-y-4">
            <div className="flex items-center gap-2 pb-2 border-b border-neutral-100">
              <Globe className="w-4 h-4 text-primary-500" />
              <h3 className="font-heading text-sm font-bold text-neutral-700">
                Perfil público
              </h3>
              <span className="text-[11px] text-neutral-400">
                (visible en la sección /emprendedores)
              </span>
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Biografía / Historia de la marca
              </label>
              <textarea
                name="publicBio"
                value={form.publicBio}
                onChange={handleChange}
                rows={3}
                placeholder="Contá brevemente qué crea el emprendedor y qué hace únicas sus piezas..."
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 resize-none"
              />
            </div>

            <ImageUploadField
              label="Foto de portada (opcional)"
              imageUrl={form.coverImageUrl}
              pendingFile={pendingCoverFile}
              onFileSelect={handleCoverFileSelect}
              onUrlChange={handleManualCoverUrlChange}
              onClear={handleClearCover}
              disabled={submitting}
              previewAspect="landscape"
            />

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Localidad / Ubicación
                </label>
                <input
                  type="text"
                  name="location"
                  value={form.location}
                  onChange={handleChange}
                  maxLength={120}
                  placeholder="Ej. Tandil, Buenos Aires"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-neutral-600 mb-1">
                  Instagram
                </label>
                <input
                  type="text"
                  name="instagramHandle"
                  value={form.instagramHandle}
                  onChange={handleChange}
                  maxLength={100}
                  placeholder="Ej. @almaceramica"
                  className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
              </div>
            </div>
          </div>

          <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-neutral-100">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 cursor-pointer"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-2 px-5 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-60 cursor-pointer"
            >
              {submitting && <Loader2 className="w-4 h-4 animate-spin" />}
              {uploadingCover
                ? "Subiendo imagen..."
                : isEdit
                  ? "Guardar cambios"
                  : "Crear emprendedor"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
