import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  Search,
  ScanBarcode,
  ShoppingCart,
  Plus,
  Minus,
  Trash2,
  Banknote,
  CreditCard,
  QrCode,
  AtSign,
  CheckCircle2,
  AlertCircle,
  Loader2,
  MessageCircle,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
  Clock,
  Store,
} from "lucide-react";
import {
  searchPosProducts,
  createPosSale,
  createPosReservation,
  listAdminMerchants,
} from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { buildWhatsappUrl, formatDateTimeAr } from "../../utils/dateAr";

const PAGE_SIZE = 16;

const PAYMENT_OPTIONS = [
  { value: "CASH", label: "Efectivo", icon: Banknote },
  { value: "CARD", label: "Tarjeta", icon: CreditCard },
  { value: "TRANSFER_QR", label: "Transferencia / QR", icon: QrCode },
];

const PAYMENT_LABELS = {
  CASH: "Efectivo",
  CARD: "Tarjeta",
  TRANSFER_QR: "Transferencia / QR",
};

const SEMAPHORE_META = {
  RED: { label: "Sin stock", cls: "bg-accent-red-100 text-accent-red-600 border-accent-red-200" },
  YELLOW: {
    label: "Bajo",
    cls: "bg-accent-yellow-100 text-accent-yellow-700 border-accent-yellow-300",
  },
  GREEN: {
    label: "Disponible",
    cls: "bg-accent-green-100 text-accent-green-700 border-accent-green-200",
  },
};

const EXPIRY_PRESETS = [
  { id: "none", label: "Sin vencimiento" },
  { id: "24h", label: "+24 hs" },
  { id: "48h", label: "+48 hs" },
  { id: "72h", label: "+72 hs" },
  { id: "custom", label: "Personalizado" },
];

function normalizeSkuForMatch(raw) {
  return String(raw || "")
    .trim()
    .toUpperCase()
    .replace(/\s+/g, "-");
}

function computePresetExpiryIso(preset, customDateTimeLocal) {
  if (preset === "none") return null;
  if (preset === "custom") {
    if (!customDateTimeLocal) return null;
    const d = new Date(customDateTimeLocal);
    return Number.isNaN(d.getTime()) ? null : d.toISOString();
  }
  const hoursMap = { "24h": 24, "48h": 48, "72h": 72 };
  const hours = hoursMap[preset];
  if (!hours) return null;
  return new Date(Date.now() + hours * 60 * 60 * 1000).toISOString();
}

export function AdminPos() {
  const searchInputRef = useRef(null);
  const igHandleInputRef = useRef(null);

  // Catalog search state
  const [products, setProducts] = useState([]);
  const [pageInfo, setPageInfo] = useState({ number: 0, totalPages: 0, totalElements: 0 });
  const [merchants, setMerchants] = useState([]);
  const [searchInput, setSearchInput] = useState("");
  const [appliedSearch, setAppliedSearch] = useState("");
  const [merchantFilter, setMerchantFilter] = useState("");
  const [page, setPage] = useState(0);
  const [loadingProducts, setLoadingProducts] = useState(true);
  const [scanningSku, setScanningSku] = useState(false);
  const [productsError, setProductsError] = useState("");

  // Cart & operation mode
  const [cart, setCart] = useState([]);
  const [cartNotice, setCartNotice] = useState("");
  const [mode, setMode] = useState("SALE"); // "SALE" | "RESERVATION"

  // Sale fields
  const [paymentMethod, setPaymentMethod] = useState("CASH");
  const [customerName, setCustomerName] = useState("");
  const [customerPhone, setCustomerPhone] = useState("");
  const [notes, setNotes] = useState("");

  // IG Live fields
  const [customerIgHandle, setCustomerIgHandle] = useState("");
  const [expiryPreset, setExpiryPreset] = useState("48h");
  const [customExpiry, setCustomExpiry] = useState("");

  // Submission & receipt state
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState("");
  const [completedOrder, setCompletedOrder] = useState(null);

  useEffect(() => {
    listAdminMerchants()
      .then((data) => setMerchants(Array.isArray(data) ? data : []))
      .catch(() => {});
  }, []);

  // Debounce search query
  useEffect(() => {
    const timer = setTimeout(() => {
      const trimmed = searchInput.trim();
      if (trimmed !== appliedSearch) {
        setPage(0);
        setAppliedSearch(trimmed);
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput, appliedSearch]);

  // Focus @usuario when switching to IG Live mode
  useEffect(() => {
    if (mode === "RESERVATION" && !completedOrder) {
      setTimeout(() => igHandleInputRef.current?.focus(), 50);
    }
  }, [mode, completedOrder]);

  const loadProducts = useCallback(async () => {
    setLoadingProducts(true);
    setProductsError("");
    try {
      const data = await searchPosProducts({
        q: appliedSearch || undefined,
        merchantId: merchantFilter || undefined,
        page,
        size: PAGE_SIZE,
      });
      const content = Array.isArray(data?.content) ? data.content : [];
      setProducts(content);
      setPageInfo({
        number: data?.number ?? 0,
        totalPages: data?.totalPages ?? 0,
        totalElements: data?.totalElements ?? 0,
      });
      // Sync live stockAvailable for any item already in cart
      if (content.length > 0) {
        const byId = new Map(content.map((p) => [p.id, p]));
        setCart((prev) =>
          prev.map((item) => {
            const fresh = byId.get(item.product.id);
            return fresh ? { ...item, product: fresh } : item;
          })
        );
      }
    } catch (err) {
      setProductsError(err?.detail || "No pudimos cargar los productos para caja POS.");
    } finally {
      setLoadingProducts(false);
    }
  }, [appliedSearch, merchantFilter, page]);

  useEffect(() => {
    loadProducts();
  }, [loadProducts]);

  const showCartNotice = (msg) => {
    setCartNotice(msg);
    setTimeout(() => {
      setCartNotice((curr) => (curr === msg ? "" : curr));
    }, 3200);
  };

  const addProductToCart = (product) => {
    if (!product) return;
    if (product.stockAvailable <= 0) {
      showCartNotice(`"${product.name}" (${product.sku}) no tiene stock disponible.`);
      return;
    }

    setCompletedOrder(null);
    setSubmitError("");

    setCart((prev) => {
      const existing = prev.find((i) => i.product.id === product.id);
      if (existing) {
        if (existing.quantity >= product.stockAvailable) {
          showCartNotice(
            `Máximo disponible alcanzado para "${product.name}" (${product.stockAvailable} u.).`
          );
          return prev;
        }
        return prev.map((i) =>
          i.product.id === product.id
            ? { ...i, product, quantity: i.quantity + 1 }
            : i
        );
      }
      return [...prev, { product, quantity: 1 }];
    });
  };

  const updateCartQuantity = (productId, nextQty) => {
    setSubmitError("");
    setCart((prev) => {
      const target = prev.find((i) => i.product.id === productId);
      if (!target) return prev;
      if (nextQty <= 0) {
        return prev.filter((i) => i.product.id !== productId);
      }
      if (nextQty > target.product.stockAvailable) {
        showCartNotice(
          `Máximo disponible para "${target.product.name}": ${target.product.stockAvailable} u.`
        );
        return prev.map((i) =>
          i.product.id === productId
            ? { ...i, quantity: target.product.stockAvailable }
            : i
        );
      }
      return prev.map((i) =>
        i.product.id === productId ? { ...i, quantity: nextQty } : i
      );
    });
  };

  const removeFromCart = (productId) => {
    setSubmitError("");
    setCart((prev) => prev.filter((i) => i.product.id !== productId));
  };

  // Enter shortcut: exact SKU add (checks current page first, then queries backend by sku directly)
  const handleSearchKeyDown = async (e) => {
    if (e.key !== "Enter") return;
    const raw = searchInput.trim();
    if (!raw || scanningSku) return;

    e.preventDefault();
    const normalized = normalizeSkuForMatch(raw);

    // 1. Check current page first
    const localMatch = products.find(
      (p) => normalizeSkuForMatch(p.sku) === normalized
    );
    if (localMatch) {
      addProductToCart(localMatch);
      setSearchInput("");
      setAppliedSearch("");
      setPage(0);
      searchInputRef.current?.focus();
      return;
    }

    // 2. Query backend directly by exact SKU before discarding
    setScanningSku(true);
    try {
      const res = await searchPosProducts({ sku: raw, size: 5 });
      const content = Array.isArray(res?.content) ? res.content : [];
      const exactMatch =
        content.find((p) => normalizeSkuForMatch(p.sku) === normalized) ||
        (content.length === 1 ? content[0] : null);

      if (exactMatch) {
        addProductToCart(exactMatch);
        setSearchInput("");
        setAppliedSearch("");
        setPage(0);
        searchInputRef.current?.focus();
      } else {
        // Fallback: apply regular text search immediately
        setPage(0);
        setAppliedSearch(raw);
      }
    } catch {
      setPage(0);
      setAppliedSearch(raw);
    } finally {
      setScanningSku(false);
    }
  };

  const subtotalAmount = useMemo(
    () =>
      cart.reduce(
        (acc, item) => acc + Number(item.product.unitPrice || 0) * item.quantity,
        0
      ),
    [cart]
  );

  const totalUnits = useMemo(
    () => cart.reduce((acc, item) => acc + item.quantity, 0),
    [cart]
  );

  const cartQtyById = useMemo(() => {
    const map = new Map();
    cart.forEach((item) => map.set(item.product.id, item.quantity));
    return map;
  }, [cart]);

  const handleResetOperation = () => {
    setCompletedOrder(null);
    setCart([]);
    setCustomerName("");
    setCustomerPhone("");
    setCustomerIgHandle("");
    setNotes("");
    setExpiryPreset("48h");
    setCustomExpiry("");
    setSubmitError("");
    setTimeout(() => searchInputRef.current?.focus(), 50);
  };

  const handleConfirmOperation = async (e) => {
    e.preventDefault();
    if (cart.length === 0 || submitting) return;

    setSubmitError("");

    const itemsPayload = cart.map((item) => ({
      productId: item.product.id,
      quantity: item.quantity,
    }));

    if (mode === "RESERVATION") {
      const igTrimmed = customerIgHandle.trim();
      const nameTrimmed = customerName.trim();
      if (!igTrimmed && !nameTrimmed) {
        setSubmitError(
          "Indicá al menos el @usuario de Instagram o el nombre de la clienta para crear la reserva."
        );
        igHandleInputRef.current?.focus();
        return;
      }
      if (expiryPreset === "custom" && !customExpiry) {
        setSubmitError("Seleccioná la fecha y hora de vencimiento personalizada o elegí otro preset.");
        return;
      }
    }

    setSubmitting(true);
    try {
      let created;
      if (mode === "SALE") {
        created = await createPosSale({
          items: itemsPayload,
          paymentMethod,
          customerName: customerName.trim() || null,
          customerPhone: customerPhone.trim() || null,
          notes: notes.trim() || null,
        });
      } else {
        const expiresAt = computePresetExpiryIso(expiryPreset, customExpiry);
        created = await createPosReservation({
          items: itemsPayload,
          customerIgHandle: customerIgHandle.trim() || null,
          customerName: customerName.trim() || null,
          customerPhone: customerPhone.trim() || null,
          notes: notes.trim() || null,
          reservationExpiresAt: expiresAt,
        });
      }

      setCompletedOrder(created);
      setCart([]);
      setCustomerName("");
      setCustomerPhone("");
      setCustomerIgHandle("");
      setNotes("");
      loadProducts();
    } catch (err) {
      setSubmitError(
        err?.detail ||
          (mode === "SALE"
            ? "No pudimos registrar la venta presencial."
            : "No pudimos registrar la reserva de IG Live.")
      );
      if (err?.status === 409) {
        loadProducts();
      }
    } finally {
      setSubmitting(false);
    }
  };

  const receiptWhatsappUrl = useMemo(() => {
    if (!completedOrder?.customerPhone) return null;
    const isReservation = completedOrder.status === "RESERVED_IG_LIVE";
    const greeting = completedOrder.customerName || completedOrder.customerIgHandle || "hola";
    const msg = isReservation
      ? `¡Hola ${greeting}! Tu reserva #${completedOrder.orderNumber} en Las Mili y Una por ${formatArs(completedOrder.totalAmount)} ya quedó registrada. Cuando quieras coordinamos el pago y la entrega.`
      : `¡Hola ${greeting}! Te enviamos el resumen de tu compra #${completedOrder.orderNumber} en Las Mili y Una por ${formatArs(completedOrder.totalAmount)}. ¡Muchas gracias!`;
    return buildWhatsappUrl(completedOrder.customerPhone, msg);
  }, [completedOrder]);

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700 flex items-center gap-2">
            <ScanBarcode className="w-6 h-6 text-primary-500" />
            Caja POS y Reservas IG Live
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Buscá por nombre o escaneá/escribí un SKU exacto y presioná{" "}
            <kbd className="px-1.5 py-0.5 text-[11px] font-mono bg-neutral-100 border border-neutral-200 rounded">
              Enter
            </kbd>{" "}
            para agregar directo al carrito.
          </p>
        </div>

        <button
          type="button"
          onClick={loadProducts}
          disabled={loadingProducts}
          className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer self-start sm:self-auto"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loadingProducts ? "animate-spin" : ""}`} />
          Actualizar stock
        </button>
      </div>

      {/* Main 2-column POS workspace */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* Left column: Search & Product Grid */}
        <section className="lg:col-span-7 space-y-4">
          {/* Search & merchant filter bar */}
          <div className="bg-white rounded-2xl border border-neutral-100 shadow-2xs p-4 space-y-3">
            <div className="grid grid-cols-1 sm:grid-cols-12 gap-3">
              <div className="sm:col-span-8 relative">
                <Search className="w-4 h-4 text-neutral-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
                <input
                  ref={searchInputRef}
                  type="text"
                  value={searchInput}
                  onChange={(e) => setSearchInput(e.target.value)}
                  onKeyDown={handleSearchKeyDown}
                  placeholder="Escanear SKU + Enter o buscar por nombre..."
                  className="w-full pl-10 pr-10 py-2.5 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                />
                {scanningSku && (
                  <Loader2 className="w-4 h-4 text-primary-500 animate-spin absolute right-3.5 top-1/2 -translate-y-1/2" />
                )}
              </div>

              <div className="sm:col-span-4">
                <select
                  value={merchantFilter}
                  onChange={(e) => {
                    setMerchantFilter(e.target.value);
                    setPage(0);
                  }}
                  aria-label="Filtrar por emprendedor"
                  className="w-full px-3 py-2.5 text-sm rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
                >
                  <option value="">Todos los emprendedores</option>
                  {merchants.map((m) => (
                    <option key={m.merchantId} value={m.merchantId}>
                      {m.brandName} ({m.skuPrefix})
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {cartNotice && (
              <div className="px-3 py-2 rounded-xl bg-accent-yellow-100/80 border border-accent-yellow-300 text-accent-yellow-800 text-xs font-medium flex items-center gap-2">
                <AlertCircle className="w-4 h-4 shrink-0" />
                <span>{cartNotice}</span>
              </div>
            )}

            {productsError && (
              <div
                role="alert"
                className="px-3 py-2.5 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs font-medium flex items-center gap-2"
              >
                <AlertCircle className="w-4 h-4 shrink-0" />
                <span>{productsError}</span>
              </div>
            )}
          </div>

          {/* Product cards */}
          <div className="bg-white rounded-2xl border border-neutral-100 shadow-2xs p-4">
            {loadingProducts && products.length === 0 ? (
              <div className="py-16 flex flex-col items-center justify-center text-neutral-400 gap-2">
                <Loader2 className="w-6 h-6 animate-spin text-primary-400" />
                <span className="text-xs">Cargando productos POS...</span>
              </div>
            ) : products.length === 0 ? (
              <div className="py-14 text-center text-neutral-400 space-y-1">
                <p className="text-sm font-semibold text-neutral-600">
                  No encontramos productos vendibles en POS
                </p>
                <p className="text-xs">
                  Probá con otro SKU, nombre o quitando el filtro de emprendedor.
                </p>
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                {products.map((product) => {
                  const inCartQty = cartQtyById.get(product.id) || 0;
                  const outOfStock = product.stockAvailable <= 0;
                  const atMax = inCartQty >= product.stockAvailable;
                  const sem = SEMAPHORE_META[product.stockSemaphore] || SEMAPHORE_META.GREEN;

                  return (
                    <button
                      key={product.id}
                      type="button"
                      disabled={outOfStock}
                      onClick={() => addProductToCart(product)}
                      className={`text-left p-3.5 rounded-xl border transition-all flex flex-col justify-between gap-2.5 ${
                        outOfStock
                          ? "border-neutral-100 bg-neutral-50/70 opacity-60 cursor-not-allowed"
                          : inCartQty > 0
                          ? "border-primary-300 bg-primary-100/20 hover:border-primary-400 cursor-pointer"
                          : "border-neutral-200/80 hover:border-primary-300 hover:bg-neutral-50/60 cursor-pointer"
                      }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <span className="inline-block font-mono text-[11px] font-bold text-primary-600 bg-primary-100/60 px-2 py-0.5 rounded-md">
                            {product.sku}
                          </span>
                          <h3 className="text-sm font-bold text-neutral-700 mt-1 line-clamp-2 leading-snug">
                            {product.name}
                          </h3>
                          <p className="text-[11px] text-neutral-400 truncate mt-0.5">
                            {product.merchantName}
                          </p>
                        </div>

                        {inCartQty > 0 && (
                          <span className="shrink-0 inline-flex items-center justify-center min-w-[24px] h-6 px-1.5 rounded-full bg-primary-400 text-white text-xs font-bold">
                            {inCartQty}
                          </span>
                        )}
                      </div>

                      <div className="flex items-center justify-between gap-2 pt-1 border-t border-neutral-100">
                        <span className="font-heading text-base font-bold text-neutral-800">
                          {formatArs(product.unitPrice)}
                        </span>
                        <div className="flex items-center gap-1.5">
                          <span
                            className={`text-[11px] font-semibold px-2 py-0.5 rounded-full border ${sem.cls}`}
                          >
                            Stock: {product.stockAvailable}
                          </span>
                          {!outOfStock && !atMax && (
                            <span className="p-1 rounded-lg bg-primary-100/70 text-primary-600">
                              <Plus className="w-3.5 h-3.5" />
                            </span>
                          )}
                        </div>
                      </div>
                    </button>
                  );
                })}
              </div>
            )}

            {/* Pagination */}
            {pageInfo.totalPages > 1 && (
              <div className="mt-4 pt-3 border-t border-neutral-100 flex items-center justify-between text-xs text-neutral-500">
                <span>
                  Página {pageInfo.number + 1} de {pageInfo.totalPages} ({pageInfo.totalElements}{" "}
                  productos)
                </span>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    disabled={pageInfo.number <= 0 || loadingProducts}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
                  >
                    <ChevronLeft className="w-3.5 h-3.5" />
                    Anterior
                  </button>
                  <button
                    type="button"
                    disabled={pageInfo.number + 1 >= pageInfo.totalPages || loadingProducts}
                    onClick={() => setPage((p) => p + 1)}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
                  >
                    Siguiente
                    <ChevronRight className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            )}
          </div>
        </section>

        {/* Right column: Active Cart / Checkout or Receipt */}
        <aside className="lg:col-span-5 bg-white rounded-2xl border border-neutral-100 shadow-2xs overflow-hidden lg:sticky lg:top-20">
          {completedOrder ? (
            <div className="p-5 space-y-4">
              <div className="p-4 rounded-2xl bg-accent-green-100/70 border border-accent-green-200 space-y-2">
                <div className="flex items-center gap-2 text-accent-green-800 font-bold text-base">
                  <CheckCircle2 className="w-5 h-5 text-accent-green-600 shrink-0" />
                  <span>
                    {completedOrder.status === "RESERVED_IG_LIVE"
                      ? "Reserva IG Live registrada"
                      : "Venta presencial confirmada"}
                  </span>
                </div>
                <div className="flex items-center justify-between text-xs text-accent-green-800">
                  <span className="font-mono font-bold text-sm">
                    #{completedOrder.orderNumber}
                  </span>
                  <span className="font-heading text-lg font-bold">
                    {formatArs(completedOrder.totalAmount)}
                  </span>
                </div>
                <div className="text-xs text-accent-green-700 space-y-0.5 pt-1 border-t border-accent-green-200/70">
                  {completedOrder.paymentMethod && (
                    <p>
                      Medio de pago:{" "}
                      <strong>
                        {PAYMENT_LABELS[completedOrder.paymentMethod] ||
                          completedOrder.paymentMethod}
                      </strong>
                    </p>
                  )}
                  {completedOrder.customerIgHandle && (
                    <p>
                      Instagram: <strong>{completedOrder.customerIgHandle}</strong>
                    </p>
                  )}
                  {completedOrder.customerName && (
                    <p>
                      Clienta: <strong>{completedOrder.customerName}</strong>
                    </p>
                  )}
                  {completedOrder.reservationExpiresAt && (
                    <p>
                      Vence: <strong>{formatDateTimeAr(completedOrder.reservationExpiresAt)}</strong>
                    </p>
                  )}
                </div>
              </div>

              {/* Items summary */}
              <div className="space-y-2">
                <h3 className="text-xs font-bold uppercase tracking-wider text-neutral-400">
                  Detalle de ítems
                </h3>
                <ul className="divide-y divide-neutral-100 border border-neutral-100 rounded-xl">
                  {(completedOrder.items || []).map((item) => (
                    <li
                      key={item.id}
                      className="px-3 py-2 flex items-center justify-between gap-2 text-xs"
                    >
                      <div className="min-w-0">
                        <p className="font-semibold text-neutral-700 truncate">
                          {item.quantity}x {item.productName}
                        </p>
                        <p className="text-[11px] font-mono text-neutral-400">{item.sku}</p>
                      </div>
                      <span className="font-semibold text-neutral-700 shrink-0">
                        {formatArs(item.subtotalAmount)}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>

              <div className="flex flex-col sm:flex-row gap-2 pt-2">
                {receiptWhatsappUrl && (
                  <a
                    href={receiptWhatsappUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="flex-1 inline-flex items-center justify-center gap-1.5 px-4 py-2.5 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 transition-colors"
                  >
                    <MessageCircle className="w-4 h-4" />
                    Enviar por WhatsApp
                  </a>
                )}
                <button
                  type="button"
                  onClick={handleResetOperation}
                  className="flex-1 inline-flex items-center justify-center gap-1.5 px-4 py-2.5 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 transition-colors cursor-pointer"
                >
                  <Plus className="w-4 h-4" />
                  Nueva venta
                </button>
              </div>
            </div>
          ) : (
            <form onSubmit={handleConfirmOperation} className="flex flex-col">
              {/* Mode selector tabs */}
              <div className="grid grid-cols-2 border-b border-neutral-100 bg-neutral-50/70 p-1.5 gap-1.5">
                <button
                  type="button"
                  onClick={() => {
                    setMode("SALE");
                    setSubmitError("");
                  }}
                  className={`flex items-center justify-center gap-1.5 py-2 px-3 rounded-xl text-xs font-bold transition-all cursor-pointer ${
                    mode === "SALE"
                      ? "bg-white text-primary-600 shadow-2xs border border-primary-200"
                      : "text-neutral-500 hover:text-neutral-700"
                  }`}
                >
                  <Store className="w-3.5 h-3.5" />
                  Venta Presencial
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setMode("RESERVATION");
                    setSubmitError("");
                  }}
                  className={`flex items-center justify-center gap-1.5 py-2 px-3 rounded-xl text-xs font-bold transition-all cursor-pointer ${
                    mode === "RESERVATION"
                      ? "bg-white text-primary-600 shadow-2xs border border-primary-200"
                      : "text-neutral-500 hover:text-neutral-700"
                  }`}
                >
                  <AtSign className="w-3.5 h-3.5" />
                  Reserva IG Live
                </button>
              </div>

              {/* Cart items list */}
              <div className="p-4 border-b border-neutral-100 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2 text-xs font-bold text-neutral-700">
                    <ShoppingCart className="w-4 h-4 text-primary-500" />
                    <span>Carrito POS ({totalUnits} u.)</span>
                  </div>
                  {cart.length > 0 && (
                    <button
                      type="button"
                      onClick={() => {
                        setCart([]);
                        setSubmitError("");
                      }}
                      className="text-[11px] font-semibold text-neutral-400 hover:text-accent-red-600 cursor-pointer"
                    >
                      Vaciar
                    </button>
                  )}
                </div>

                {cart.length === 0 ? (
                  <div className="py-6 text-center text-xs text-neutral-400 bg-neutral-50/70 rounded-xl border border-dashed border-neutral-200">
                    Tocá productos de la lista o escaneá un SKU para armar la venta.
                  </div>
                ) : (
                  <ul className="space-y-2 max-h-60 overflow-y-auto pr-1">
                    {cart.map(({ product, quantity }) => (
                      <li
                        key={product.id}
                        className="p-2.5 rounded-xl bg-neutral-50/80 border border-neutral-100 flex items-center justify-between gap-2"
                      >
                        <div className="min-w-0 flex-1">
                          <p className="text-xs font-bold text-neutral-700 truncate">
                            {product.name}
                          </p>
                          <p className="text-[11px] text-neutral-400">
                            <span className="font-mono">{product.sku}</span> ·{" "}
                            {formatArs(product.unitPrice)} c/u
                          </p>
                        </div>

                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            type="button"
                            onClick={() => updateCartQuantity(product.id, quantity - 1)}
                            aria-label="Disminuir cantidad"
                            className="p-1 rounded-lg bg-white border border-neutral-200 hover:bg-neutral-100 text-neutral-600 cursor-pointer"
                          >
                            <Minus className="w-3 h-3" />
                          </button>
                          <span className="w-6 text-center text-xs font-bold text-neutral-800">
                            {quantity}
                          </span>
                          <button
                            type="button"
                            disabled={quantity >= product.stockAvailable}
                            onClick={() => updateCartQuantity(product.id, quantity + 1)}
                            aria-label="Aumentar cantidad"
                            className="p-1 rounded-lg bg-white border border-neutral-200 hover:bg-neutral-100 text-neutral-600 disabled:opacity-40 cursor-pointer"
                          >
                            <Plus className="w-3 h-3" />
                          </button>
                          <button
                            type="button"
                            onClick={() => removeFromCart(product.id)}
                            aria-label="Quitar ítem"
                            className="p-1 rounded-lg text-neutral-400 hover:text-accent-red-600 hover:bg-accent-red-100/50 cursor-pointer ml-0.5"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </li>
                    ))}
                  </ul>
                )}

                <div className="flex items-center justify-between pt-2 border-t border-neutral-100">
                  <span className="text-xs font-semibold text-neutral-500">Total a cobrar</span>
                  <span className="font-heading text-xl font-bold text-neutral-800">
                    {formatArs(subtotalAmount)}
                  </span>
                </div>
              </div>

              {/* Operation specific form */}
              <div className="p-4 space-y-3.5">
                {mode === "SALE" ? (
                  <>
                    <div>
                      <span className="block text-xs font-semibold text-neutral-600 mb-1.5">
                        Método de pago *
                      </span>
                      <div className="grid grid-cols-3 gap-2">
                        {PAYMENT_OPTIONS.map(({ value, label, icon: Icon }) => (
                          <button
                            key={value}
                            type="button"
                            onClick={() => setPaymentMethod(value)}
                            className={`flex flex-col items-center justify-center gap-1 p-2.5 rounded-xl border text-[11px] font-bold transition-colors cursor-pointer ${
                              paymentMethod === value
                                ? "border-primary-400 bg-primary-100/40 text-primary-600"
                                : "border-neutral-200 text-neutral-500 hover:bg-neutral-50"
                            }`}
                          >
                            <Icon className="w-4 h-4" />
                            <span className="text-center leading-tight">{label}</span>
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                      <div>
                        <label className="block text-xs font-semibold text-neutral-600 mb-1">
                          Clienta (opcional)
                        </label>
                        <input
                          type="text"
                          value={customerName}
                          onChange={(e) => setCustomerName(e.target.value)}
                          maxLength={150}
                          placeholder="Nombre"
                          className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                        />
                      </div>
                      <div>
                        <label className="block text-xs font-semibold text-neutral-600 mb-1">
                          Teléfono (opcional)
                        </label>
                        <input
                          type="text"
                          value={customerPhone}
                          onChange={(e) => setCustomerPhone(e.target.value)}
                          maxLength={50}
                          placeholder="+54 9 2494..."
                          className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                        />
                      </div>
                    </div>
                  </>
                ) : (
                  <>
                    <div>
                      <label className="block text-xs font-bold text-neutral-700 mb-1">
                        @usuario de Instagram *
                      </label>
                      <div className="relative">
                        <AtSign className="w-4 h-4 text-primary-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
                        <input
                          ref={igHandleInputRef}
                          type="text"
                          value={customerIgHandle}
                          onChange={(e) => setCustomerIgHandle(e.target.value)}
                          maxLength={100}
                          placeholder="@usuaria.ig"
                          className="w-full pl-9 pr-3 py-2.5 text-sm font-medium rounded-xl border border-primary-300 bg-primary-100/15 focus:outline-none focus:border-primary-500"
                        />
                      </div>
                      <p className="text-[11px] text-neutral-400 mt-1">
                        Requerido el @usuario o el nombre de la clienta. Bloquea stock temporalmente sin acreditar cuenta corriente.
                      </p>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                      <div>
                        <label className="block text-xs font-semibold text-neutral-600 mb-1">
                          Nombre (opcional)
                        </label>
                        <input
                          type="text"
                          value={customerName}
                          onChange={(e) => setCustomerName(e.target.value)}
                          maxLength={150}
                          placeholder="Nombre real"
                          className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                        />
                      </div>
                      <div>
                        <label className="block text-xs font-semibold text-neutral-600 mb-1">
                          WhatsApp / Teléfono (opcional)
                        </label>
                        <input
                          type="text"
                          value={customerPhone}
                          onChange={(e) => setCustomerPhone(e.target.value)}
                          maxLength={50}
                          placeholder="+54 9 2494..."
                          className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                        />
                      </div>
                    </div>

                    <div>
                      <span className="flex items-center gap-1.5 text-xs font-semibold text-neutral-600 mb-1.5">
                        <Clock className="w-3.5 h-3.5 text-neutral-400" />
                        Vencimiento de la reserva (opcional)
                      </span>
                      <div className="flex flex-wrap gap-1.5">
                        {EXPIRY_PRESETS.map((preset) => (
                          <button
                            key={preset.id}
                            type="button"
                            onClick={() => setExpiryPreset(preset.id)}
                            className={`px-2.5 py-1.5 rounded-lg text-[11px] font-semibold border transition-colors cursor-pointer ${
                              expiryPreset === preset.id
                                ? "border-primary-400 bg-primary-100/50 text-primary-600"
                                : "border-neutral-200 text-neutral-500 hover:bg-neutral-50"
                            }`}
                          >
                            {preset.label}
                          </button>
                        ))}
                      </div>
                      {expiryPreset === "custom" && (
                        <input
                          type="datetime-local"
                          value={customExpiry}
                          onChange={(e) => setCustomExpiry(e.target.value)}
                          className="mt-2 w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                        />
                      )}
                    </div>
                  </>
                )}

                <div>
                  <label className="block text-xs font-semibold text-neutral-600 mb-1">
                    Notas (opcional)
                  </label>
                  <input
                    type="text"
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    maxLength={1000}
                    placeholder={
                      mode === "SALE"
                        ? "Ej. Regalo envuelto, seña..."
                        : "Ej. Combinó color rosa en vivo..."
                    }
                    className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                  />
                </div>

                {submitError && (
                  <div
                    role="alert"
                    className="p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs font-medium flex items-start gap-2"
                  >
                    <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                    <span>{submitError}</span>
                  </div>
                )}

                <button
                  type="submit"
                  disabled={cart.length === 0 || submitting}
                  className="w-full inline-flex items-center justify-center gap-2 py-3 px-4 rounded-xl text-sm font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-50 transition-colors cursor-pointer"
                >
                  {submitting ? (
                    <Loader2 className="w-4 h-4 animate-spin" />
                  ) : mode === "SALE" ? (
                    <CheckCircle2 className="w-4 h-4" />
                  ) : (
                    <AtSign className="w-4 h-4" />
                  )}
                  {submitting
                    ? "Procesando..."
                    : mode === "SALE"
                    ? `Confirmar venta (${formatArs(subtotalAmount)})`
                    : `Reservar para IG Live (${formatArs(subtotalAmount)})`}
                </button>
              </div>
            </form>
          )}
        </aside>
      </div>
    </div>
  );
}
