import { useEffect, useState } from "react";
import { X, Loader2, AlertCircle } from "lucide-react";
import { createAdminProduct, updateAdminProduct } from "../../api/adminApi";
import { uploadImageToCloudinary } from "../../api/cloudinaryUpload";
import { ImageUploadField } from "./ImageUploadField";

const CHANNEL_OPTIONS = [
  { value: "BOTH", label: "Tienda Web + Local POS" },
  { value: "WEB_ONLY", label: "Solo Tienda Web" },
  { value: "POS_ONLY", label: "Solo Local POS" },
];

const IMAGE_STATUS_OPTIONS = [
  { value: "NONE", label: "Sin imagen" },
  { value: "PENDING_APPROVAL", label: "Pendiente de aprobación" },
  { value: "APPROVED", label: "Aprobada (visible en web)" },
];

function buildInitialForm(product, defaultMerchantId) {
  if (product) {
    return {
      merchantId: product.merchantId || "",
      categoryId: product.categoryId || "",
      sku: product.sku || "",
      name: product.name || "",
      description: product.description || "",
      unitPrice: product.unitPrice != null ? String(product.unitPrice) : "",
      stockAvailable: product.stockAvailable != null ? String(product.stockAvailable) : "0",
      lowStockThreshold:
        product.lowStockThreshold != null ? String(product.lowStockThreshold) : "2",
      channelVisibility: product.channelVisibility || "BOTH",
      imageUrl: product.imageUrl || "",
      imageStatus: product.imageStatus || "NONE",
      isActive: Boolean(product.isActive),
    };
  }
  return {
    merchantId: defaultMerchantId || "",
    categoryId: "",
    sku: "",
    name: "",
    description: "",
    unitPrice: "",
    stockAvailable: "0",
    lowStockThreshold: "2",
    channelVisibility: "BOTH",
    imageUrl: "",
    imageStatus: "NONE",
    isActive: true,
  };
}

export function ProductFormModal({
  open,
  product,
  merchants,
  categories,
  defaultMerchantId,
  onClose,
  onSaved,
}) {
  const isEdit = Boolean(product);
  const [form, setForm] = useState(() => buildInitialForm(product, defaultMerchantId));
  const [pendingImageFile, setPendingImageFile] = useState(null);
  const [uploadingImage, setUploadingImage] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (open) {
      setForm(buildInitialForm(product, defaultMerchantId));
      setPendingImageFile(null);
      setUploadingImage(false);
      setError("");
      setFieldErrors({});
    }
  }, [open, product, defaultMerchantId]);

  if (!open) {
    return null;
  }

  const handleImageFileSelect = (file) => {
    setError("");
    setPendingImageFile(file);
    setForm((prev) => ({
      ...prev,
      imageStatus: "APPROVED",
    }));
  };

  const handleManualImageUrlChange = (urlValue) => {
    setError("");
    setPendingImageFile(null);
    setForm((prev) => {
      const trimmed = urlValue.trim();
      let nextStatus = prev.imageStatus;
      if (!trimmed) {
        nextStatus = "NONE";
      } else if (prev.imageStatus === "NONE") {
        nextStatus = "APPROVED";
      }
      return { ...prev, imageUrl: urlValue, imageStatus: nextStatus };
    });
  };

  const handleClearImage = () => {
    setError("");
    setPendingImageFile(null);
    setForm((prev) => ({
      ...prev,
      imageUrl: "",
      imageStatus: "NONE",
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

    const unitPriceNum = Number(form.unitPrice);
    const stockNum = Number(form.stockAvailable);
    const thresholdNum = Number(form.lowStockThreshold);

    if (!isEdit && !form.merchantId) {
      setError("Seleccioná un emprendedor.");
      return;
    }
    if (!form.sku.trim()) {
      setError("El código SKU es obligatorio.");
      return;
    }
    if (!form.name.trim()) {
      setError("El nombre del producto es obligatorio.");
      return;
    }
    if (form.unitPrice === "" || Number.isNaN(unitPriceNum) || unitPriceNum < 0) {
      setError("Ingresá un precio unitario válido (mayor o igual a 0).");
      return;
    }
    if (
      form.stockAvailable === "" ||
      Number.isNaN(stockNum) ||
      !Number.isInteger(stockNum) ||
      stockNum < 0
    ) {
      setError("El stock disponible debe ser un número entero mayor o igual a 0.");
      return;
    }
    if (
      form.lowStockThreshold === "" ||
      Number.isNaN(thresholdNum) ||
      !Number.isInteger(thresholdNum) ||
      thresholdNum < 0
    ) {
      setError("El umbral de bajo stock debe ser un número entero mayor o igual a 0.");
      return;
    }

    setSubmitting(true);
    setError("");
    setFieldErrors({});

    try {
      let resolvedImageUrl = form.imageUrl.trim();
      if (pendingImageFile) {
        setUploadingImage(true);
        try {
          const uploaded = await uploadImageToCloudinary(pendingImageFile, "products");
          resolvedImageUrl = uploaded.secureUrl;
          // Evitar resubir si falla la validación/guardado del producto en el paso siguiente
          setForm((prev) => ({ ...prev, imageUrl: resolvedImageUrl }));
          setPendingImageFile(null);
        } finally {
          setUploadingImage(false);
        }
      }

      const resolvedImageStatus = resolvedImageUrl ? form.imageStatus : "NONE";
      let saved;
      if (isEdit) {
        const payload = {
          sku: form.sku.trim(),
          name: form.name.trim(),
          description: form.description.trim(),
          unitPrice: unitPriceNum,
          stockAvailable: stockNum,
          lowStockThreshold: thresholdNum,
          channelVisibility: form.channelVisibility,
          imageUrl: resolvedImageUrl,
          imageStatus: resolvedImageStatus,
          isActive: form.isActive,
        };
        if (form.categoryId) {
          payload.categoryId = form.categoryId;
        }
        saved = await updateAdminProduct(product.id, payload);
      } else {
        const payload = {
          merchantId: form.merchantId,
          categoryId: form.categoryId || null,
          sku: form.sku.trim(),
          name: form.name.trim(),
          description: form.description.trim() || null,
          unitPrice: unitPriceNum,
          stockAvailable: stockNum,
          lowStockThreshold: thresholdNum,
          channelVisibility: form.channelVisibility,
          imageUrl: resolvedImageUrl || null,
          imageStatus: resolvedImageStatus,
          isActive: form.isActive,
        };
        saved = await createAdminProduct(payload);
      }
      onSaved(saved, isEdit);
      onClose();
    } catch (err) {
      setError(err?.detail || err?.message || "No pudimos guardar el producto.");
      if (err?.errors && typeof err.errors === "object") {
        setFieldErrors(err.errors);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const selectedMerchant = merchants.find((m) => m.merchantId === form.merchantId);

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="product-modal-title"
        className="w-full max-w-2xl bg-white rounded-2xl shadow-xl border border-neutral-100 max-h-[92vh] flex flex-col overflow-hidden"
      >
        {/* Header */}
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between">
          <div>
            <h2 id="product-modal-title" className="font-heading text-base font-bold">
              {isEdit ? "Editar Producto" : "Agregar Producto"}
            </h2>
            <p className="text-xs text-primary-100 mt-0.5">
              {isEdit
                ? `SKU actual: ${product.sku}`
                : "El prefijo del emprendedor se antepone automáticamente si no lo incluís."}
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

        <form onSubmit={handleSubmit} className="p-6 space-y-4 overflow-y-auto">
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

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Emprendedor *
              </label>
              <select
                name="merchantId"
                value={form.merchantId}
                onChange={handleChange}
                disabled={isEdit}
                required
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400 disabled:bg-neutral-100 disabled:text-neutral-500 disabled:cursor-not-allowed"
              >
                <option value="">Seleccioná un emprendedor</option>
                {merchants.map((m) => (
                  <option key={m.merchantId} value={m.merchantId}>
                    {m.brandName} ({m.skuPrefix})
                  </option>
                ))}
              </select>
              {isEdit && (
                <p className="text-[11px] text-neutral-400 mt-1">
                  El emprendedor no puede modificarse en un producto ya creado.
                </p>
              )}
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Categoría
              </label>
              <select
                name="categoryId"
                value={form.categoryId}
                onChange={handleChange}
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
              >
                <option value="">Sin categoría</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                    {!c.isActive ? " (inactiva)" : ""}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Código SKU *
              </label>
              <input
                type="text"
                name="sku"
                value={form.sku}
                onChange={handleChange}
                required
                maxLength={80}
                placeholder={selectedMerchant ? `${selectedMerchant.skuPrefix}-001` : "Ej. C1"}
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>

            <div className="sm:col-span-2">
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Nombre del producto *
              </label>
              <input
                type="text"
                name="name"
                value={form.name}
                onChange={handleChange}
                required
                maxLength={200}
                placeholder="Ej. Taza Cerámica Artesanal"
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-neutral-600 mb-1">
              Descripción (opcional)
            </label>
            <textarea
              name="description"
              value={form.description}
              onChange={handleChange}
              rows={2}
              placeholder="Detalles de materiales, medidas o cuidados..."
              className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 resize-none"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Precio unitario (ARS) *
              </label>
              <input
                type="number"
                name="unitPrice"
                value={form.unitPrice}
                onChange={handleChange}
                required
                min="0"
                step="0.01"
                placeholder="12500"
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Stock disponible *
              </label>
              <input
                type="number"
                name="stockAvailable"
                value={form.stockAvailable}
                onChange={handleChange}
                required
                min="0"
                step="1"
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Umbral stock bajo
              </label>
              <input
                type="number"
                name="lowStockThreshold"
                value={form.lowStockThreshold}
                onChange={handleChange}
                required
                min="0"
                step="1"
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Visibilidad de canal
              </label>
              <select
                name="channelVisibility"
                value={form.channelVisibility}
                onChange={handleChange}
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
              >
                {CHANNEL_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-semibold text-neutral-600 mb-1">
                Estado de imagen
              </label>
              <select
                name="imageStatus"
                value={form.imageStatus}
                onChange={handleChange}
                disabled={!pendingImageFile && !form.imageUrl.trim()}
                className="w-full px-3 py-2 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400 disabled:bg-neutral-100 disabled:text-neutral-400"
              >
                {IMAGE_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <ImageUploadField
            label="Foto del producto (opcional)"
            helperText="Solo las imágenes con estado Aprobada se muestran en la tienda pública."
            imageUrl={form.imageUrl}
            pendingFile={pendingImageFile}
            onFileSelect={handleImageFileSelect}
            onUrlChange={handleManualImageUrlChange}
            onClear={handleClearImage}
            disabled={submitting}
            previewAspect="square"
          />

          <label className="inline-flex items-center gap-2 cursor-pointer select-none pt-1">
            <input
              type="checkbox"
              name="isActive"
              checked={form.isActive}
              onChange={handleChange}
              className="w-4 h-4 rounded accent-primary-400 cursor-pointer"
            />
            <span className="text-xs font-semibold text-neutral-600">
              Producto activo (habilitado para venta)
            </span>
          </label>

          <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-neutral-100">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 transition-colors cursor-pointer"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-2 px-5 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-60 transition-colors cursor-pointer"
            >
              {submitting && <Loader2 className="w-4 h-4 animate-spin" />}
              {uploadingImage
                ? "Subiendo imagen..."
                : isEdit
                  ? "Guardar cambios"
                  : "Crear producto"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
