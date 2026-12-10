import { useState } from "react";
import { ImageOff, ShoppingBag } from "lucide-react";
import { formatArs } from "../utils/formatters";

export function ProductCard({ product, onAddToCart }) {
  const [imgFailed, setImgFailed] = useState(false);

  const name = product.name;
  const vendor = product.merchantBrandName || product.vendor || "Emprendedor";
  const price = product.unitPrice ?? product.price ?? 0;
  const image = product.imageUrl ?? product.image ?? null;
  const inStock =
    typeof product.inStock === "boolean"
      ? product.inStock
      : (product.stockAvailable ?? 1) > 0;
  const stockAvailable = product.stockAvailable;
  const showImage = Boolean(image) && !imgFailed;

  return (
    <div className="group relative bg-white rounded-2xl border border-neutral-100 overflow-hidden shadow-xs hover:shadow-lg transition-all duration-300 flex flex-col justify-between">
      <div className="relative aspect-square w-full bg-neutral-100 overflow-hidden">
        {showImage ? (
          <img
            src={image}
            alt={name}
            onError={() => setImgFailed(true)}
            className={`w-full h-full object-cover group-hover:scale-105 transition-transform duration-500 ease-out ${
              !inStock ? "opacity-65 grayscale-[30%]" : ""
            }`}
          />
        ) : (
          <div className="w-full h-full flex flex-col items-center justify-center bg-linear-to-br from-secondary-purple-100/60 to-primary-100/50 text-neutral-400 p-4 text-center">
            <ImageOff className="w-8 h-8 mb-1.5 text-neutral-300" />
            <span className="text-[11px] font-medium text-neutral-400">
              Foto próximamente
            </span>
          </div>
        )}

        {!inStock && (
          <span className="absolute top-3 left-3 bg-neutral-700/90 text-white text-[11px] font-bold px-2.5 py-1 rounded-full shadow-xs">
            Sin stock
          </span>
        )}

        {inStock && stockAvailable === 1 && (
          <span className="absolute top-3 left-3 bg-primary-100 text-primary-600 text-[11px] font-bold px-2.5 py-1 rounded-full border border-primary-200/60 shadow-xs">
            Última unidad
          </span>
        )}
      </div>

      {/* vendedor+producto */}
      <div className="p-4 flex-1 flex flex-col justify-between">
        <div>
          <span className="text-xs font-medium text-neutral-400">
            {vendor}
          </span>
          <h3 className="font-semibold text-sm text-neutral-600 mt-0.5 group-hover:text-primary-500 transition-colors line-clamp-1">
            {name}
          </h3>
        </div>

        <div className="mt-2 flex items-baseline justify-between gap-2">
          <span className="text-base font-bold text-neutral-600">
            {formatArs(price)}
          </span>
          {product.categoryName && (
            <span className="text-[10px] text-neutral-400 truncate">
              {product.categoryName}
            </span>
          )}
        </div>
      </div>

      <div className="p-4 pt-0">
        <button
          type="button"
          disabled={!inStock}
          onClick={() => inStock && onAddToCart && onAddToCart(product)}
          className={`font-heading w-full py-2.5 px-4 font-semibold text-xs rounded-xl transition-all duration-200 flex items-center justify-center gap-2 shadow-xs ${
            inStock
              ? "bg-primary-400 hover:bg-primary-500 active:bg-primary-600 text-white cursor-pointer group-hover:shadow-md"
              : "bg-neutral-100 text-neutral-400 cursor-not-allowed"
          }`}
        >
          <ShoppingBag className="w-3.5 h-3.5" />
          {inStock ? "Agregar al Carrito" : "Sin stock"}
        </button>
      </div>
    </div>
  );
}
