import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { ProductCard } from "./ProductCard";
import { getPublicProducts } from "../api/publicApi";
import { useCart } from "../context/CartContext";

export function BestSellersSection() {
  const { addItem } = useCart();
  const [products, setProducts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    getPublicProducts({ size: 4, sort: "createdAt,desc", onlyInStock: true }, controller.signal)
      .then((page) => {
        setProducts(Array.isArray(page?.content) ? page.content : []);
        setError(null);
      })
      .catch((err) => {
        if (err.name !== "AbortError") {
          setError(err.detail || "No pudimos cargar los productos destacados.");
        }
      })
      .finally(() => setLoading(false));

    return () => controller.abort();
  }, []);

  return (
    <section className="w-full py-12 bg-white px-4 md:px-8">
      <div className="w-full max-w-7xl mx-auto">
        <div className="flex items-center justify-between mb-8">
          <div>
            <h2 className="text-2xl md:text-3xl font-bold text-neutral-600 tracking-tight">
              Los más vendidos
            </h2>
            <p className="text-sm text-neutral-300 mt-1">
              Las piezas favoritas creadas por emprendedores locales
            </p>
          </div>

          <Link
            to="/catalogo"
            className="text-sm font-semibold text-primary-500 hover:text-primary-600 underline-offset-4 hover:underline transition-colors"
          >
            Ver todos &rarr;
          </Link>
        </div>

        {loading && (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
            {[1, 2, 3, 4].map((n) => (
              <div
                key={n}
                className="h-80 rounded-2xl bg-neutral-100/70 animate-pulse"
              />
            ))}
          </div>
        )}

        {!loading && error && (
          <p className="text-sm text-neutral-500 py-6">{error}</p>
        )}

        {!loading && !error && products.length === 0 && (
          <p className="text-sm text-neutral-400 py-6">
            Próximamente vas a encontrar los productos destacados del local.
          </p>
        )}

        {!loading && !error && products.length > 0 && (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
            {products.map((product) => (
              <ProductCard
                key={product.id}
                product={product}
                onAddToCart={(item) => addItem(item)}
              />
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
