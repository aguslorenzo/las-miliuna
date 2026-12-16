import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Search,
  Plus,
  Download,
  Upload,
  Tag,
  Save,
  RotateCcw,
  Pencil,
  Check,
  ImageOff,
  Loader2,
  AlertCircle,
  CheckCircle2,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
} from "lucide-react";
import {
  listAdminProducts,
  listAdminMerchants,
  listAdminCategories,
  batchUpdateAdminProducts,
  updateAdminProduct,
  exportMerchantCatalogCsv,
} from "../../api/adminApi";
import { ProductFormModal } from "../../components/admin/ProductFormModal";
import { CategoriesModal } from "../../components/admin/CategoriesModal";
import { CsvExportModal } from "../../components/admin/CsvExportModal";
import { CsvImportModal } from "../../components/admin/CsvImportModal";
import { ConfirmDialog } from "../../components/admin/ConfirmDialog";

const PAGE_SIZE = 20;

const SEMAPHORE_META = {
  RED: { label: "Sin stock", cls: "bg-accent-red-100 text-accent-red-600 border-accent-red-200" },
  YELLOW: {
    label: "Stock bajo",
    cls: "bg-accent-yellow-100 text-accent-yellow-700 border-accent-yellow-300",
  },
  GREEN: {
    label: "Óptimo",
    cls: "bg-accent-green-100 text-accent-green-700 border-accent-green-200",
  },
};

const IMAGE_STATUS_META = {
  NONE: { label: "Sin foto", cls: "bg-neutral-100 text-neutral-500" },
  PENDING_APPROVAL: { label: "Pendiente", cls: "bg-accent-yellow-100 text-accent-yellow-700" },
  APPROVED: { label: "Aprobada", cls: "bg-accent-green-100 text-accent-green-700" },
};

function computeSemaphore(stock, threshold) {
  const s = Number(stock);
  const t = Number(threshold ?? 2);
  if (Number.isNaN(s) || s <= 0) return "RED";
  if (s <= t) return "YELLOW";
  return "GREEN";
}

function slugifyFilenamePart(raw) {
  return String(raw || "emprendedor")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "") || "emprendedor";
}

export function AdminCatalog() {
  const [products, setProducts] = useState([]);
  const [pageInfo, setPageInfo] = useState({
    number: 0,
    totalPages: 0,
    totalElements: 0,
  });
  const [merchants, setMerchants] = useState([]);
  const [categories, setCategories] = useState([]);

  // Filters
  const [searchInput, setSearchInput] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [merchantFilter, setMerchantFilter] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("");
  const [semaphoreFilter, setSemaphoreFilter] = useState("");
  const [imageStatusFilter, setImageStatusFilter] = useState("");
  const [activeFilter, setActiveFilter] = useState("");
  const [page, setPage] = useState(0);

  // Loading & feedback
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [concurrencyConflict, setConcurrencyConflict] = useState(false);
  const [toast, setToast] = useState("");

  // Dirty rows: { [productId]: { version, changes: { stockAvailable?, unitPrice?, isActive?, imageStatus? }, rawInputs: { stockAvailable?, unitPrice? } } }
  const [dirtyRows, setDirtyRows] = useState({});
  const [savingBatch, setSavingBatch] = useState(false);
  const [approvingId, setApprovingId] = useState(null);
  const [downloadingCsv, setDownloadingCsv] = useState(false);

  // Modals
  const [productModalOpen, setProductModalOpen] = useState(false);
  const [editingProduct, setEditingProduct] = useState(null);
  const [categoriesModalOpen, setCategoriesModalOpen] = useState(false);
  const [csvExportModalOpen, setCsvExportModalOpen] = useState(false);
  const [csvImportModalOpen, setCsvImportModalOpen] = useState(false);
  const [confirmState, setConfirmState] = useState({
    open: false,
    title: "",
    description: "",
    confirmLabel: "Descartar y continuar",
    tone: "warning",
    onConfirm: null,
    onCancel: null,
  });

  const closeConfirmDialog = () => {
    setConfirmState((prev) => ({
      ...prev,
      open: false,
      onConfirm: null,
      onCancel: null,
    }));
  };

  // Debounce search input
  useEffect(() => {
    const timer = setTimeout(() => {
      const trimmed = searchInput.trim();
      if (trimmed !== appliedSearch) {
        if (Object.keys(dirtyRows).length > 0) {
          setConfirmState({
            open: true,
            title: "Cambios sin guardar",
            description:
              "Tenés cambios sin guardar en la grilla. ¿Querés descartarlos y aplicar la búsqueda?",
            confirmLabel: "Descartar y buscar",
            tone: "warning",
            onConfirm: () => {
              setDirtyRows({});
              setConcurrencyConflict(false);
              setPage(0);
              setAppliedSearch(trimmed);
              closeConfirmDialog();
            },
            onCancel: () => {
              setSearchInput(appliedSearch);
              closeConfirmDialog();
            },
          });
          return;
        }
        setDirtyRows({});
        setConcurrencyConflict(false);
        setPage(0);
        setAppliedSearch(trimmed);
      }
    }, 350);
    return () => clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchInput]);

  const loadMetadata = useCallback(async () => {
    try {
      const [merchantsData, categoriesData] = await Promise.all([
        listAdminMerchants(),
        listAdminCategories(),
      ]);
      setMerchants(Array.isArray(merchantsData) ? merchantsData : []);
      setCategories(Array.isArray(categoriesData) ? categoriesData : []);
    } catch {
      // Errors on metadata will surface if products also fail
    }
  }, []);

  useEffect(() => {
    loadMetadata();
  }, [loadMetadata]);

  const loadProducts = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await listAdminProducts({
        merchantId: merchantFilter || undefined,
        categoryId: categoryFilter || undefined,
        isActive: activeFilter === "" ? undefined : activeFilter === "true",
        stockSemaphore: semaphoreFilter || undefined,
        imageStatus: imageStatusFilter || undefined,
        q: appliedSearch || undefined,
        page,
        size: PAGE_SIZE,
      });
      setProducts(Array.isArray(data?.content) ? data.content : []);
      setPageInfo({
        number: data?.number ?? 0,
        totalPages: data?.totalPages ?? 0,
        totalElements: data?.totalElements ?? 0,
      });
    } catch (err) {
      setError(err?.detail || "No pudimos cargar el catálogo de productos.");
    } finally {
      setLoading(false);
    }
  }, [
    merchantFilter,
    categoryFilter,
    activeFilter,
    semaphoreFilter,
    imageStatusFilter,
    appliedSearch,
    page,
  ]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const showToast = (msg) => {
    setToast(msg);
    setTimeout(() => {
      setToast((curr) => (curr === msg ? "" : curr));
    }, 3500);
  };

  const dirtyCount = Object.keys(dirtyRows).length;

  const categoriesById = useMemo(
    () => new Map(categories.map((cat) => [cat.id, cat])),
    [categories],
  );

  const handleCategoriesChanged = async () => {
    await loadMetadata();
    if (Object.keys(dirtyRows).length === 0) {
      loadProducts();
    }
  };

  const hasInvalidDirtyValues = useMemo(() => {
    return Object.values(dirtyRows).some((entry) => {
      if ("stockAvailable" in entry.rawInputs) {
        const val = entry.rawInputs.stockAvailable;
        const n = Number(val);
        if (val === "" || Number.isNaN(n) || !Number.isInteger(n) || n < 0) {
          return true;
        }
      }
      if ("unitPrice" in entry.rawInputs) {
        const val = entry.rawInputs.unitPrice;
        const n = Number(val);
        if (val === "" || Number.isNaN(n) || n < 0) {
          return true;
        }
      }
      return false;
    });
  }, [dirtyRows]);

  const runWithDirtyGuard = (action) => {
    if (dirtyCount === 0) {
      action();
      return;
    }
    setConfirmState({
      open: true,
      title: "Descartar cambios sin guardar",
      description: `Tenés ${dirtyCount} fila(s) con cambios sin guardar. ¿Querés descartarlos para continuar?`,
      confirmLabel: "Descartar y continuar",
      tone: "warning",
      onConfirm: () => {
        setDirtyRows({});
        setConcurrencyConflict(false);
        closeConfirmDialog();
        action();
      },
      onCancel: closeConfirmDialog,
    });
  };

  const handleFilterChange = (setter) => (e) => {
    const nextValue = e.target.value;
    runWithDirtyGuard(() => {
      setPage(0);
      setter(nextValue);
    });
  };

  const handlePageChange = (nextPage) => {
    runWithDirtyGuard(() => {
      setPage(nextPage);
    });
  };

  const updateInlineField = (product, field, rawValue) => {
    setConcurrencyConflict(false);
    setError("");

    setDirtyRows((prev) => {
      const existing = prev[product.id] || {
        version: product.version,
        changes: {},
        rawInputs: {},
      };
      const nextChanges = { ...existing.changes };
      const nextRawInputs = { ...existing.rawInputs };

      if (field === "stockAvailable") {
        nextRawInputs.stockAvailable = rawValue;
        const parsed = Number(rawValue);
        const isValid =
          rawValue !== "" && !Number.isNaN(parsed) && Number.isInteger(parsed) && parsed >= 0;
        if (isValid && parsed === product.stockAvailable) {
          delete nextChanges.stockAvailable;
          delete nextRawInputs.stockAvailable;
        } else {
          nextChanges.stockAvailable = parsed;
        }
      } else if (field === "unitPrice") {
        nextRawInputs.unitPrice = rawValue;
        const parsed = Number(rawValue);
        const original = Number(product.unitPrice);
        const isValid = rawValue !== "" && !Number.isNaN(parsed) && parsed >= 0;
        if (isValid && parsed === original) {
          delete nextChanges.unitPrice;
          delete nextRawInputs.unitPrice;
        } else {
          nextChanges.unitPrice = parsed;
        }
      } else if (field === "isActive") {
        const boolVal = Boolean(rawValue);
        if (boolVal === Boolean(product.isActive)) {
          delete nextChanges.isActive;
        } else {
          nextChanges.isActive = boolVal;
        }
      }

      const hasAny =
        Object.keys(nextChanges).length > 0 || Object.keys(nextRawInputs).length > 0;
      if (!hasAny) {
        const copy = { ...prev };
        delete copy[product.id];
        return copy;
      }

      return {
        ...prev,
        [product.id]: {
          version: existing.version,
          changes: nextChanges,
          rawInputs: nextRawInputs,
        },
      };
    });
  };

  const handleQuickApproveImage = async (product) => {
    if (approvingId) return;
    setApprovingId(product.id);
    setError("");
    try {
      const updated = await updateAdminProduct(product.id, { imageStatus: "APPROVED" });
      setProducts((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
      // Reconcile version in dirtyRows to prevent self-inflicted 409 CONCURRENCY_CONFLICT
      setDirtyRows((prev) => {
        if (!prev[updated.id]) return prev;
        const nextChanges = { ...prev[updated.id].changes };
        delete nextChanges.imageStatus;
        const hasAny =
          Object.keys(nextChanges).length > 0 ||
          Object.keys(prev[updated.id].rawInputs).length > 0;
        if (!hasAny) {
          const copy = { ...prev };
          delete copy[updated.id];
          return copy;
        }
        return {
          ...prev,
          [updated.id]: {
            ...prev[updated.id],
            version: updated.version,
            changes: nextChanges,
          },
        };
      });
      showToast(`Imagen de "${updated.name}" aprobada para la tienda pública.`);
    } catch (err) {
      setError(err?.detail || "No pudimos aprobar la imagen.");
    } finally {
      setApprovingId(null);
    }
  };

  const handleSaveBatch = async () => {
    if (dirtyCount === 0 || hasInvalidDirtyValues || savingBatch) return;
    setSavingBatch(true);
    setError("");
    setConcurrencyConflict(false);

    const items = Object.entries(dirtyRows).map(([id, entry]) => {
      const payload = { id, version: entry.version };
      if ("stockAvailable" in entry.changes) {
        payload.stockAvailable = entry.changes.stockAvailable;
      }
      if ("unitPrice" in entry.changes) {
        payload.unitPrice = entry.changes.unitPrice;
      }
      if ("isActive" in entry.changes) {
        payload.isActive = entry.changes.isActive;
      }
      return payload;
    });

    try {
      const updatedList = await batchUpdateAdminProducts(items);
      const updatedMap = new Map(updatedList.map((p) => [p.id, p]));
      setProducts((prev) => prev.map((p) => updatedMap.get(p.id) || p));
      setDirtyRows({});
      showToast(`Se guardaron ${updatedList.length} producto(s) correctamente.`);
    } catch (err) {
      if (err?.status === 409 && err?.errorCode === "CONCURRENCY_CONFLICT") {
        setConcurrencyConflict(true);
        setError(
          err.detail ||
            "Uno o más productos fueron modificados por otra operación mientras editabas. Recargá el catálogo para ver los valores actuales."
        );
      } else {
        setError(err?.detail || "No pudimos guardar los cambios en lote.");
      }
    } finally {
      setSavingBatch(false);
    }
  };

  const handleDiscardChanges = () => {
    setDirtyRows({});
    setConcurrencyConflict(false);
    setError("");
  };

  const handleReloadAfterConflict = () => {
    setDirtyRows({});
    setConcurrencyConflict(false);
    setError("");
    loadProducts();
  };

  const handleProductSaved = (savedProduct, isEdit) => {
    if (isEdit) {
      setProducts((prev) => prev.map((p) => (p.id === savedProduct.id ? savedProduct : p)));
      // Remove from dirtyRows because full edit persisted authoritative state with new @Version
      setDirtyRows((prev) => {
        if (!prev[savedProduct.id]) return prev;
        const copy = { ...prev };
        delete copy[savedProduct.id];
        return copy;
      });
      showToast(`Producto "${savedProduct.name}" actualizado.`);
    } else {
      loadProducts();
      showToast(`Producto "${savedProduct.name}" creado (${savedProduct.sku}).`);
    }
  };

  const triggerCsvDownloadForMerchant = async (targetMerchantId) => {
    setDownloadingCsv(true);
    setError("");
    try {
      const { blob } = await exportMerchantCatalogCsv(targetMerchantId);
      const merchant = merchants.find((m) => m.merchantId === targetMerchantId);
      const filename = `catalogo-${slugifyFilenamePart(merchant?.brandName || targetMerchantId)}.csv`;
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
      showToast(`Descarga iniciada: ${filename}`);
    } catch (err) {
      setError(err?.detail || "No pudimos descargar el catálogo CSV.");
      throw err;
    } finally {
      setDownloadingCsv(false);
    }
  };

  const handleExportClick = () => {
    if (merchantFilter) {
      triggerCsvDownloadForMerchant(merchantFilter).catch(() => {});
    } else {
      setCsvExportModalOpen(true);
    }
  };

  const handleOpenEditModal = (product) => {
    if (dirtyRows[product.id]) {
      setConfirmState({
        open: true,
        title: "Fila con cambios locales",
        description:
          "Esta fila tiene cambios inline sin guardar. Al abrir la edición completa, guardar reemplazará esos cambios locales. ¿Querés continuar?",
        confirmLabel: "Continuar a edición",
        tone: "warning",
        onConfirm: () => {
          closeConfirmDialog();
          setEditingProduct(product);
          setProductModalOpen(true);
        },
        onCancel: closeConfirmDialog,
      });
      return;
    }
    setEditingProduct(product);
    setProductModalOpen(true);
  };

  return (
    <div className="space-y-5">
      {/* Page header & primary actions */}
      <div className="flex flex-col xl:flex-row xl:items-center xl:justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700">
            Catálogo y Stock
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Editá stock y precios directamente en la grilla, aprobá fotos y gestioná planillas CSV.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleSaveBatch}
            disabled={dirtyCount === 0 || hasInvalidDirtyValues || savingBatch}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:bg-neutral-200 disabled:text-neutral-400 disabled:cursor-not-allowed transition-colors cursor-pointer"
          >
            {savingBatch ? (
              <Loader2 className="w-4 h-4 animate-spin" />
            ) : (
              <Save className="w-4 h-4" />
            )}
            Guardar cambios
            {dirtyCount > 0 && (
              <span className="ml-0.5 px-1.5 py-0.5 rounded-full bg-white/25 text-[11px]">
                {dirtyCount}
              </span>
            )}
          </button>

          {dirtyCount > 0 && (
            <button
              type="button"
              onClick={handleDiscardChanges}
              disabled={savingBatch}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
            >
              <RotateCcw className="w-3.5 h-3.5" />
              Descartar
            </button>
          )}

          <button
            type="button"
            onClick={() => {
              setEditingProduct(null);
              setProductModalOpen(true);
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-neutral-700 hover:bg-neutral-800 transition-colors cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Agregar Producto
          </button>

          <button
            type="button"
            onClick={handleExportClick}
            disabled={downloadingCsv}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold text-neutral-700 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
          >
            {downloadingCsv ? (
              <Loader2 className="w-3.5 h-3.5 animate-spin" />
            ) : (
              <Download className="w-3.5 h-3.5 text-primary-500" />
            )}
            Descargar CSV
          </button>

          <button
            type="button"
            onClick={() => setCsvImportModalOpen(true)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold text-neutral-700 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
          >
            <Upload className="w-3.5 h-3.5 text-primary-500" />
            Cargar CSV
          </button>

          <button
            type="button"
            onClick={() => setCategoriesModalOpen(true)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl text-xs font-semibold text-neutral-700 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
          >
            <Tag className="w-3.5 h-3.5 text-primary-500" />
            Categorías
          </button>
        </div>
      </div>

      {/* Feedback banners */}
      {toast && (
        <div
          role="status"
          className="flex items-center gap-2 px-4 py-2.5 rounded-xl bg-accent-green-100 border border-accent-green-200 text-accent-green-800 text-xs font-semibold"
        >
          <CheckCircle2 className="w-4 h-4 shrink-0 text-accent-green-600" />
          <span>{toast}</span>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 px-4 py-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs"
        >
          <div className="flex items-start gap-2">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span className="font-medium">{error}</span>
          </div>
          {concurrencyConflict && (
            <button
              type="button"
              onClick={handleReloadAfterConflict}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-white border border-accent-red-200 text-accent-red-700 font-bold hover:bg-accent-red-50 transition-colors cursor-pointer shrink-0"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Recargar catálogo
            </button>
          )}
        </div>
      )}

      {/* Filters card */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-4 space-y-3">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-3">
          <div className="relative lg:col-span-2">
            <Search className="w-4 h-4 text-neutral-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Buscar por SKU o nombre (sin tildes)..."
              className="w-full pl-9 pr-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
          </div>

          <select
            value={merchantFilter}
            onChange={handleFilterChange(setMerchantFilter)}
            aria-label="Filtrar por emprendedor"
            className="px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
          >
            <option value="">Todos los emprendedores</option>
            {merchants.map((m) => (
              <option key={m.merchantId} value={m.merchantId}>
                {m.brandName}
              </option>
            ))}
          </select>

          <select
            value={categoryFilter}
            onChange={handleFilterChange(setCategoryFilter)}
            aria-label="Filtrar por categoría"
            className="px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
          >
            <option value="">Todas las categorías</option>
            {categories.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>

          <select
            value={semaphoreFilter}
            onChange={handleFilterChange(setSemaphoreFilter)}
            aria-label="Filtrar por semáforo de stock"
            className="px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
          >
            <option value="">Todo el stock</option>
            <option value="RED">Rojo (Sin stock)</option>
            <option value="YELLOW">Amarillo (Stock bajo)</option>
            <option value="GREEN">Verde (Óptimo)</option>
          </select>

          <div className="grid grid-cols-2 gap-2">
            <select
              value={imageStatusFilter}
              onChange={handleFilterChange(setImageStatusFilter)}
              aria-label="Filtrar por estado de imagen"
              className="px-2.5 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
            >
              <option value="">Fotos: Todas</option>
              <option value="PENDING_APPROVAL">Pendientes</option>
              <option value="APPROVED">Aprobadas</option>
              <option value="NONE">Sin foto</option>
            </select>

            <select
              value={activeFilter}
              onChange={handleFilterChange(setActiveFilter)}
              aria-label="Filtrar por estado activo"
              className="px-2.5 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
            >
              <option value="">Estado: Todos</option>
              <option value="true">Activos</option>
              <option value="false">Inactivos</option>
            </select>
          </div>
        </div>
      </div>

      {/* Editable Grid Table */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[920px]">
            <thead>
              <tr className="bg-neutral-50/80 border-b border-neutral-100 text-[11px] uppercase tracking-wider text-neutral-400">
                <th className="py-3 px-4 font-bold">Foto</th>
                <th className="py-3 px-3 font-bold">SKU</th>
                <th className="py-3 px-3 font-bold">Producto</th>
                <th className="py-3 px-3 font-bold">Emprendedor</th>
                <th className="py-3 px-3 font-bold">Categoría</th>
                <th className="py-3 px-3 font-bold">Stock</th>
                <th className="py-3 px-3 font-bold">Precio (ARS)</th>
                <th className="py-3 px-3 font-bold text-center">Activo</th>
                <th className="py-3 px-4 font-bold text-right">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-neutral-100 text-xs">
              {loading ? (
                <tr>
                  <td colSpan={9} className="py-12 text-center text-neutral-400">
                    <span className="inline-flex items-center gap-2">
                      <Loader2 className="w-4 h-4 animate-spin text-primary-400" />
                      Cargando productos...
                    </span>
                  </td>
                </tr>
              ) : products.length === 0 ? (
                <tr>
                  <td colSpan={9} className="py-12 text-center text-neutral-400">
                    No se encontraron productos con los filtros seleccionados.
                  </td>
                </tr>
              ) : (
                products.map((product) => {
                  const dirty = dirtyRows[product.id];
                  const isDirty = Boolean(dirty);

                  const stockValue =
                    dirty && "stockAvailable" in dirty.rawInputs
                      ? dirty.rawInputs.stockAvailable
                      : String(product.stockAvailable);
                  const priceValue =
                    dirty && "unitPrice" in dirty.rawInputs
                      ? dirty.rawInputs.unitPrice
                      : String(product.unitPrice);
                  const activeValue =
                    dirty && "isActive" in dirty.changes
                      ? dirty.changes.isActive
                      : Boolean(product.isActive);

                  const stockNum = Number(stockValue);
                  const stockInvalid =
                    stockValue === "" ||
                    Number.isNaN(stockNum) ||
                    !Number.isInteger(stockNum) ||
                    stockNum < 0;

                  const priceNum = Number(priceValue);
                  const priceInvalid =
                    priceValue === "" || Number.isNaN(priceNum) || priceNum < 0;

                  const liveSemaphore = stockInvalid
                    ? product.stockSemaphore
                    : computeSemaphore(stockNum, product.lowStockThreshold);
                  const semMeta = SEMAPHORE_META[liveSemaphore] || SEMAPHORE_META.GREEN;
                  const imgMeta =
                    IMAGE_STATUS_META[product.imageStatus] || IMAGE_STATUS_META.NONE;

                  return (
                    <tr
                      key={product.id}
                      className={`transition-colors ${
                        isDirty
                          ? "bg-amber-50/70 hover:bg-amber-50"
                          : "hover:bg-neutral-50/70"
                      }`}
                    >
                      {/* Thumbnail + Image Status */}
                      <td className="py-2.5 px-4">
                        <div className="flex items-center gap-2.5">
                          {product.imageUrl ? (
                            <img
                              src={product.imageUrl}
                              alt={product.name}
                              className="w-10 h-10 rounded-lg object-cover border border-neutral-200 bg-neutral-50 shrink-0"
                            />
                          ) : (
                            <div className="w-10 h-10 rounded-lg border border-neutral-200 bg-neutral-50 flex items-center justify-center text-neutral-300 shrink-0">
                              <ImageOff className="w-4 h-4" />
                            </div>
                          )}
                          <div className="flex flex-col items-start gap-1">
                            <span
                              className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${imgMeta.cls}`}
                            >
                              {imgMeta.label}
                            </span>
                            {product.imageStatus === "PENDING_APPROVAL" && (
                              <button
                                type="button"
                                onClick={() => handleQuickApproveImage(product)}
                                disabled={approvingId === product.id}
                                className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-accent-green-100 hover:bg-accent-green-200 text-accent-green-700 text-[10px] font-bold transition-colors cursor-pointer"
                              >
                                {approvingId === product.id ? (
                                  <Loader2 className="w-2.5 h-2.5 animate-spin" />
                                ) : (
                                  <Check className="w-2.5 h-2.5" />
                                )}
                                Aprobar
                              </button>
                            )}
                          </div>
                        </div>
                      </td>

                      {/* SKU */}
                      <td className="py-2.5 px-3 font-mono font-semibold text-neutral-600 whitespace-nowrap">
                        {product.sku}
                      </td>

                      {/* Name */}
                      <td className="py-2.5 px-3 max-w-[220px]">
                        <p className="font-semibold text-neutral-700 truncate" title={product.name}>
                          {product.name}
                        </p>
                        {isDirty && (
                          <span className="text-[10px] font-bold text-amber-700">
                            Sin guardar
                          </span>
                        )}
                      </td>

                      {/* Merchant */}
                      <td className="py-2.5 px-3 text-neutral-600 whitespace-nowrap">
                        {product.merchantBrandName || "—"}
                      </td>

                      {/* Category */}
                      <td className="py-2.5 px-3 text-neutral-500 whitespace-nowrap">
                        {(product.categoryId &&
                          categoriesById.get(product.categoryId)?.name) ||
                          product.categoryName || (
                            <span className="text-neutral-300">—</span>
                          )}
                      </td>

                      {/* Inline Stock + Semaphore */}
                      <td className="py-2.5 px-3">
                        <div className="flex items-center gap-2">
                          <input
                            type="number"
                            min="0"
                            step="1"
                            value={stockValue}
                            onChange={(e) =>
                              updateInlineField(product, "stockAvailable", e.target.value)
                            }
                            aria-label={`Stock de ${product.name}`}
                            className={`w-20 px-2 py-1 text-xs font-semibold rounded-lg border focus:outline-none ${
                              stockInvalid
                                ? "border-accent-red-400 bg-accent-red-100/40 text-accent-red-700"
                                : "border-neutral-200 bg-white focus:border-primary-400"
                            }`}
                          />
                          <span
                            className={`px-2 py-0.5 rounded-full text-[10px] font-bold border whitespace-nowrap ${semMeta.cls}`}
                          >
                            {semMeta.label}
                          </span>
                        </div>
                      </td>

                      {/* Inline Unit Price */}
                      <td className="py-2.5 px-3">
                        <div className="relative w-28">
                          <span className="absolute left-2.5 top-1/2 -translate-y-1/2 text-neutral-400 text-[11px]">
                            $
                          </span>
                          <input
                            type="number"
                            min="0"
                            step="0.01"
                            value={priceValue}
                            onChange={(e) =>
                              updateInlineField(product, "unitPrice", e.target.value)
                            }
                            aria-label={`Precio de ${product.name}`}
                            className={`w-full pl-5 pr-2 py-1 text-xs font-semibold rounded-lg border focus:outline-none ${
                              priceInvalid
                                ? "border-accent-red-400 bg-accent-red-100/40 text-accent-red-700"
                                : "border-neutral-200 bg-white focus:border-primary-400"
                            }`}
                          />
                        </div>
                      </td>

                      {/* Active toggle */}
                      <td className="py-2.5 px-3 text-center">
                        <input
                          type="checkbox"
                          checked={activeValue}
                          onChange={(e) =>
                            updateInlineField(product, "isActive", e.target.checked)
                          }
                          aria-label={`Activo ${product.name}`}
                          className="w-4 h-4 rounded accent-primary-400 cursor-pointer"
                        />
                      </td>

                      {/* Edit full button */}
                      <td className="py-2.5 px-4 text-right">
                        <button
                          type="button"
                          onClick={() => handleOpenEditModal(product)}
                          className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-neutral-600 hover:text-primary-600 hover:bg-primary-50 transition-colors cursor-pointer"
                          title="Editar producto completo"
                        >
                          <Pencil className="w-3.5 h-3.5" />
                          Editar
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination footer */}
        {pageInfo.totalElements > 0 && (
          <div className="px-4 py-3 border-t border-neutral-100 bg-neutral-50/40 flex flex-col sm:flex-row items-center justify-between gap-2 text-xs text-neutral-500">
            <span>
              Mostrando página <strong>{pageInfo.number + 1}</strong> de{" "}
              <strong>{Math.max(pageInfo.totalPages, 1)}</strong> ({pageInfo.totalElements}{" "}
              productos)
            </span>
            <div className="flex items-center gap-1.5">
              <button
                type="button"
                disabled={pageInfo.number <= 0 || loading}
                onClick={() => handlePageChange(pageInfo.number - 1)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
              >
                <ChevronLeft className="w-3.5 h-3.5" />
                Anterior
              </button>
              <button
                type="button"
                disabled={pageInfo.number + 1 >= pageInfo.totalPages || loading}
                onClick={() => handlePageChange(pageInfo.number + 1)}
                className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
              >
                Siguiente
                <ChevronRight className="w-3.5 h-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Modals */}
      <ProductFormModal
        open={productModalOpen}
        product={editingProduct}
        merchants={merchants}
        categories={categories}
        defaultMerchantId={merchantFilter}
        onClose={() => {
          setProductModalOpen(false);
          setEditingProduct(null);
        }}
        onSaved={handleProductSaved}
      />

      <CategoriesModal
        open={categoriesModalOpen}
        onClose={() => setCategoriesModalOpen(false)}
        onChanged={handleCategoriesChanged}
      />

      <CsvExportModal
        open={csvExportModalOpen}
        merchants={merchants}
        onClose={() => setCsvExportModalOpen(false)}
        onDownload={triggerCsvDownloadForMerchant}
      />

      <CsvImportModal
        open={csvImportModalOpen}
        merchants={merchants}
        defaultMerchantId={merchantFilter}
        onClose={() => setCsvImportModalOpen(false)}
        onImportSuccess={() => {
          setDirtyRows({});
          loadProducts();
        }}
      />

      <ConfirmDialog
        open={confirmState.open}
        title={confirmState.title}
        description={confirmState.description}
        confirmLabel={confirmState.confirmLabel}
        tone={confirmState.tone}
        onConfirm={confirmState.onConfirm}
        onCancel={confirmState.onCancel || closeConfirmDialog}
      />
    </div>
  );
}
