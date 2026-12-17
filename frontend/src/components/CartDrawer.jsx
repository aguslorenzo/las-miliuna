import { useEffect } from "react";
import { Link } from "react-router-dom";
import {
  X,
  Plus,
  Minus,
  Trash2,
  ShoppingBag,
  ImageOff,
  Store,
  CreditCard,
} from "lucide-react";
import { useCart } from "../context/CartContext";
import { useStoreStatus } from "../context/StoreStatusContext";
import { formatArs } from "../utils/formatters";

export function CartDrawer() {
  const {
    cartItems,
    cartCount,
    subtotal,
    pendingOrder,
    clearPendingOrder,
    isCartOpen,
    closeCart,
    openCheckout,
    updateQuantity,
    removeItem,
    stockNotice,
    clearStockNotice,
  } = useCart();
  const { isWebPaused, refreshStatus } = useStoreStatus();

  useEffect(() => {
    if (isCartOpen) {
      refreshStatus();
    }
  }, [isCartOpen, refreshStatus]);

  return (
    <>
      {isCartOpen && (
        <div
          onClick={closeCart}
          className="fixed inset-0 bg-neutral-600/25 backdrop-blur-[2px] z-40 transition-opacity"
        />
      )}

      <aside
        aria-label="Carrito de compras"
        className={`fixed top-0 right-0 z-50 h-full w-full sm:w-96 bg-white shadow-2xl border-l border-neutral-100 flex flex-col justify-between transform transition-transform duration-300 ease-in-out ${
          isCartOpen ? "translate-x-0" : "translate-x-full"
        }`}
      >
        {/* Header */}
        <div className="px-6 py-5 border-b border-neutral-100 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <ShoppingBag className="w-5 h-5 text-primary-500" />
            <h2 className="font-heading text-base font-bold text-neutral-700">
              Tu Carrito
            </h2>
            <span className="text-xs font-semibold px-2 py-0.5 rounded-full bg-primary-100 text-primary-600">
              {cartCount}
            </span>
          </div>
          <button
            onClick={closeCart}
            className="p-1.5 rounded-full text-neutral-400 hover:text-neutral-700 hover:bg-neutral-100 transition-colors cursor-pointer"
            aria-label="Cerrar carrito"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Pending payment resume banner */}
        {pendingOrder && (
          <div className="mx-5 mt-4 p-3.5 rounded-2xl bg-primary-50/70 border border-primary-200 text-xs space-y-2">
            <div className="flex items-start justify-between gap-2">
              <p className="font-bold text-primary-700">
                Tenés un pago pendiente (#{pendingOrder.orderNumber})
              </p>
              <button
                type="button"
                onClick={clearPendingOrder}
                className="text-neutral-400 hover:text-neutral-700 font-bold cursor-pointer"
                aria-label="Descartar aviso de pago pendiente"
              >
                ×
              </button>
            </div>
            <p className="text-[11px] text-neutral-600 leading-relaxed">
              Tus productos siguen reservados. Retomá el pago directamente para no
              chocar con tu propia reserva de stock.
            </p>
            <div className="flex flex-wrap items-center gap-2 pt-0.5">
              <a
                href={pendingOrder.checkoutUrl}
                className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-primary-500 hover:bg-primary-600 text-white font-bold text-[11px] transition-colors"
              >
                <CreditCard className="w-3.5 h-3.5" />
                Retomar pago en Mercado Pago
              </a>
              {pendingOrder.publicAccessToken && (
                <Link
                  to={`/checkout/return?orderNumber=${encodeURIComponent(pendingOrder.orderNumber)}&token=${encodeURIComponent(pendingOrder.publicAccessToken)}`}
                  onClick={closeCart}
                  className="text-[11px] font-semibold text-primary-600 hover:underline"
                >
                  Ver estado
                </Link>
              )}
            </div>
          </div>
        )}

        {/* Stock notice */}
        {stockNotice && (
          <div className="mx-5 mt-4 px-3.5 py-2.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-xs flex items-center justify-between gap-2">
            <span>{stockNotice}</span>
            <button
              onClick={clearStockNotice}
              className="text-amber-600 hover:text-amber-900 font-bold cursor-pointer"
              aria-label="Cerrar aviso"
            >
              ×
            </button>
          </div>
        )}

        {/* Items list */}
        <div className="flex-1 overflow-y-auto px-5 py-4 space-y-3">
          {cartItems.length === 0 ? (
            <div className="h-full flex flex-col items-center justify-center text-center py-12 px-4 space-y-3">
              <div className="w-14 h-14 rounded-2xl bg-neutral-100 flex items-center justify-center text-neutral-400">
                <ShoppingBag className="w-7 h-7" />
              </div>
              <p className="font-heading text-sm font-bold text-neutral-600">
                Tu carrito está vacío
              </p>
              <p className="text-xs text-neutral-400 max-w-xs">
                Explorá el catálogo de emprendedores y sumá tus piezas favoritas.
              </p>
            </div>
          ) : (
            cartItems.map((item) => {
              const atMaxStock =
                typeof item.stockAvailable === "number" &&
                item.quantity >= item.stockAvailable;
              return (
                <div
                  key={item.id}
                  className="flex items-center gap-3 bg-neutral-50/70 p-3 rounded-2xl border border-neutral-100"
                >
                  {item.imageUrl ? (
                    <img
                      src={item.imageUrl}
                      alt={item.name}
                      className="w-16 h-16 object-cover rounded-xl bg-neutral-100 shrink-0"
                    />
                  ) : (
                    <div className="w-16 h-16 rounded-xl bg-neutral-100 flex items-center justify-center text-neutral-300 shrink-0">
                      <ImageOff className="w-5 h-5" />
                    </div>
                  )}

                  <div className="flex-1 min-w-0">
                    <p className="text-[11px] text-neutral-400 truncate">
                      {item.merchantBrandName}
                    </p>
                    <h4 className="font-semibold text-xs text-neutral-700 truncate">
                      {item.name}
                    </h4>
                    <p className="text-xs font-bold text-primary-500 mt-0.5">
                      {formatArs(item.unitPrice * item.quantity)}
                    </p>

                    <div className="flex items-center justify-between mt-2">
                      <div className="inline-flex items-center gap-1.5 bg-white border border-neutral-200 rounded-lg px-1.5 py-0.5">
                        <button
                          onClick={() => updateQuantity(item.id, -1)}
                          className="p-0.5 text-neutral-400 hover:text-neutral-700 cursor-pointer"
                          aria-label="Restar unidad"
                        >
                          <Minus className="w-3 h-3" />
                        </button>
                        <span className="text-xs font-bold text-neutral-700 min-w-4 text-center">
                          {item.quantity}
                        </span>
                        <button
                          onClick={() => updateQuantity(item.id, 1)}
                          disabled={atMaxStock}
                          className="p-0.5 text-neutral-400 hover:text-neutral-700 disabled:opacity-35 disabled:cursor-not-allowed cursor-pointer"
                          aria-label="Sumar unidad"
                        >
                          <Plus className="w-3 h-3" />
                        </button>
                      </div>

                      <button
                        onClick={() => removeItem(item.id)}
                        className="p-1 text-neutral-300 hover:text-red-500 transition-colors cursor-pointer"
                        aria-label={`Quitar ${item.name}`}
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  </div>
                </div>
              );
            })
          )}
        </div>

        {/* Footer */}
        <div className="px-6 py-5 border-t border-neutral-100 bg-neutral-50/50 space-y-3">
          <div className="flex items-center justify-between text-sm">
            <span className="text-neutral-500 font-medium">
              Subtotal productos
            </span>
            <span className="font-heading text-base font-bold text-neutral-700">
              {formatArs(subtotal)}
            </span>
          </div>

          <p className="text-[11px] text-neutral-400 leading-relaxed">
            El envío (si elegís entrega a domicilio) se coordina y abona aparte
            con Mili por WhatsApp.
          </p>

          {isWebPaused && (
            <div className="flex items-start gap-2 p-2.5 rounded-xl bg-amber-50 border border-amber-200 text-amber-800 text-[11px]">
              <Store className="w-4 h-4 shrink-0 mt-0.5 text-amber-600" />
              <span>
                <strong className="font-bold">Tienda en modo vidriera:</strong>{" "}
                el local físico está abierto y las compras online están pausadas
                temporalmente. Tu carrito queda guardado para cuando reabramos.
              </span>
            </div>
          )}

          <button
            onClick={openCheckout}
            disabled={cartItems.length === 0 || isWebPaused}
            className="font-heading w-full py-3 px-4 bg-primary-400 hover:bg-primary-500 active:bg-primary-600 disabled:bg-neutral-200 disabled:text-neutral-400 disabled:cursor-not-allowed text-white font-bold text-xs rounded-xl shadow-xs transition-all cursor-pointer"
          >
            {isWebPaused
              ? "Compras online pausadas"
              : "Finalizar Compra"}
          </button>
        </div>
      </aside>
    </>
  );
}
