import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";

const CART_STORAGE_KEY = "miliuna_cart_v1";
const PENDING_ORDER_STORAGE_KEY = "miliuna_pending_order_v1";

const CartContext = createContext(null);

function isPendingOrderActive(pending) {
  if (!pending || !pending.orderNumber || !pending.checkoutUrl) return false;
  if (!pending.reservationExpiresAt) return true;
  const expiresMs = Date.parse(pending.reservationExpiresAt);
  if (Number.isNaN(expiresMs)) return true;
  return expiresMs > Date.now();
}

function loadInitialPendingOrder() {
  try {
    const raw = window.localStorage.getItem(PENDING_ORDER_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!isPendingOrderActive(parsed)) {
      window.localStorage.removeItem(PENDING_ORDER_STORAGE_KEY);
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

function loadInitialCart() {
  try {
    const raw = window.localStorage.getItem(CART_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item) => item && item.id && Number(item.quantity) > 0)
      .map((item) => ({
        id: item.id,
        name: item.name || "Producto",
        merchantBrandName: item.merchantBrandName || item.vendor || "",
        sku: item.sku || "",
        unitPrice: Number(item.unitPrice ?? item.price ?? 0),
        stockAvailable:
          typeof item.stockAvailable === "number" ? item.stockAvailable : 99,
        imageUrl: item.imageUrl ?? item.image ?? null,
        quantity: Math.max(1, Math.floor(Number(item.quantity))),
      }));
  } catch {
    return [];
  }
}

export function CartProvider({ children }) {
  const [cartItems, setCartItems] = useState(loadInitialCart);
  const [pendingOrder, setPendingOrderState] = useState(loadInitialPendingOrder);
  const [isCartOpen, setIsCartOpen] = useState(false);
  const [isCheckoutOpen, setIsCheckoutOpen] = useState(false);
  const [stockNotice, setStockNotice] = useState("");
  const [catalogRefreshKey, setCatalogRefreshKey] = useState(0);

  useEffect(() => {
    try {
      window.localStorage.setItem(CART_STORAGE_KEY, JSON.stringify(cartItems));
    } catch {
      // Ignore storage quota errors
    }
  }, [cartItems]);

  const setPendingOrder = useCallback((orderRef) => {
    if (!isPendingOrderActive(orderRef)) {
      setPendingOrderState(null);
      try {
        window.localStorage.removeItem(PENDING_ORDER_STORAGE_KEY);
      } catch {
        // Ignore storage errors
      }
      return;
    }
    const normalized = {
      orderNumber: orderRef.orderNumber,
      publicAccessToken: orderRef.publicAccessToken || "",
      checkoutUrl: orderRef.checkoutUrl,
      reservationExpiresAt: orderRef.reservationExpiresAt || null,
    };
    setPendingOrderState(normalized);
    try {
      window.localStorage.setItem(
        PENDING_ORDER_STORAGE_KEY,
        JSON.stringify(normalized),
      );
    } catch {
      // Ignore storage quota errors
    }
  }, []);

  const clearPendingOrder = useCallback(() => {
    setPendingOrderState(null);
    try {
      window.localStorage.removeItem(PENDING_ORDER_STORAGE_KEY);
    } catch {
      // Ignore storage errors
    }
  }, []);

  // Automatically clear expired pendingOrder when drawer/checkout opens or on timer
  useEffect(() => {
    if (!pendingOrder) return undefined;
    if (!isPendingOrderActive(pendingOrder)) {
      clearPendingOrder();
      return undefined;
    }
    if (!pendingOrder.reservationExpiresAt) return undefined;
    const msUntilExpiry = Date.parse(pendingOrder.reservationExpiresAt) - Date.now();
    if (msUntilExpiry <= 0) {
      clearPendingOrder();
      return undefined;
    }
    const timer = setTimeout(() => {
      clearPendingOrder();
    }, Math.min(msUntilExpiry + 500, 2147483647));
    return () => clearTimeout(timer);
  }, [pendingOrder, clearPendingOrder]);

  const clearStockNotice = useCallback(() => setStockNotice(""), []);

  const triggerCatalogRefresh = useCallback(() => {
    setCatalogRefreshKey((prev) => prev + 1);
  }, []);

  const addItem = useCallback((product, { openDrawer = true } = {}) => {
    if (!product || !product.id) return false;
    const stockAvailable =
      typeof product.stockAvailable === "number" ? product.stockAvailable : 0;
    const inStock =
      typeof product.inStock === "boolean" ? product.inStock : stockAvailable > 0;

    if (!inStock || stockAvailable <= 0) {
      setStockNotice(`"${product.name}" se encuentra sin stock disponible.`);
      return false;
    }

    let addedOrUpdated = true;
    setCartItems((prev) => {
      const existing = prev.find((i) => i.id === product.id);
      if (existing) {
        if (existing.quantity >= stockAvailable) {
          setStockNotice(
            `Alcanzaste el stock máximo disponible (${stockAvailable}) para "${product.name}".`,
          );
          addedOrUpdated = false;
          return prev.map((i) =>
            i.id === product.id ? { ...i, stockAvailable } : i,
          );
        }
        setStockNotice("");
        return prev.map((i) =>
          i.id === product.id
            ? {
                ...i,
                quantity: i.quantity + 1,
                stockAvailable,
                unitPrice: Number(product.unitPrice ?? i.unitPrice),
                imageUrl: product.imageUrl ?? i.imageUrl,
              }
            : i,
        );
      }

      setStockNotice("");
      return [
        ...prev,
        {
          id: product.id,
          name: product.name,
          merchantBrandName:
            product.merchantBrandName || product.vendor || "Emprendedor",
          sku: product.sku || "",
          unitPrice: Number(product.unitPrice ?? product.price ?? 0),
          stockAvailable,
          imageUrl: product.imageUrl ?? product.image ?? null,
          quantity: 1,
        },
      ];
    });

    if (openDrawer) {
      setIsCartOpen(true);
    }
    return addedOrUpdated;
  }, []);

  const updateQuantity = useCallback((productId, delta) => {
    setCartItems((prev) =>
      prev.flatMap((item) => {
        if (item.id !== productId) return [item];
        const nextQty = item.quantity + delta;
        if (nextQty <= 0) {
          setStockNotice("");
          return [];
        }
        if (typeof item.stockAvailable === "number" && nextQty > item.stockAvailable) {
          setStockNotice(
            `Stock máximo disponible para "${item.name}": ${item.stockAvailable} u.`,
          );
          return [{ ...item, quantity: item.stockAvailable }];
        }
        setStockNotice("");
        return [{ ...item, quantity: nextQty }];
      }),
    );
  }, []);

  const removeItem = useCallback((productId) => {
    setStockNotice("");
    setCartItems((prev) => prev.filter((item) => item.id !== productId));
  }, []);

  const clearCart = useCallback(() => {
    setStockNotice("");
    setCartItems([]);
    try {
      window.localStorage.removeItem(CART_STORAGE_KEY);
    } catch {
      // Ignore storage errors
    }
  }, []);

  const openCart = useCallback(() => setIsCartOpen(true), []);
  const closeCart = useCallback(() => setIsCartOpen(false), []);

  const openCheckout = useCallback(() => {
    setIsCartOpen(false);
    setIsCheckoutOpen(true);
  }, []);
  const closeCheckout = useCallback(() => setIsCheckoutOpen(false), []);

  const cartCount = useMemo(
    () => cartItems.reduce((acc, item) => acc + item.quantity, 0),
    [cartItems],
  );

  const subtotal = useMemo(
    () =>
      cartItems.reduce(
        (acc, item) => acc + Number(item.unitPrice) * item.quantity,
        0,
      ),
    [cartItems],
  );

  return (
    <CartContext.Provider
      value={{
        cartItems,
        cartCount,
        subtotal,
        pendingOrder: isPendingOrderActive(pendingOrder) ? pendingOrder : null,
        setPendingOrder,
        clearPendingOrder,
        isCartOpen,
        openCart,
        closeCart,
        isCheckoutOpen,
        openCheckout,
        closeCheckout,
        addItem,
        updateQuantity,
        removeItem,
        clearCart,
        stockNotice,
        clearStockNotice,
        catalogRefreshKey,
        triggerCatalogRefresh,
      }}
    >
      {children}
    </CartContext.Provider>
  );
}

export function useCart() {
  const ctx = useContext(CartContext);
  if (!ctx) {
    throw new Error("useCart debe utilizarse dentro de CartProvider");
  }
  return ctx;
}
