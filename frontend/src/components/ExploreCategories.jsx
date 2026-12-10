import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { InfoCard } from "./InfoCard";
import { getPublicCategories } from "../api/publicApi";
import { getCategoryIcon } from "../utils/formatters";

export function ExploreCategories() {
  const navigate = useNavigate();
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    getPublicCategories(controller.signal)
      .then((data) => {
        setCategories(Array.isArray(data) ? data : []);
        setError(null);
      })
      .catch((err) => {
        if (err.name !== "AbortError") {
          setError(err.detail || "No pudimos cargar las categorías.");
        }
      })
      .finally(() => setLoading(false));

    return () => controller.abort();
  }, []);

  return (
    <section className="w-full py-10 bg-secondary-purple-100/40 border-b border-neutral-100 flex flex-col justify-center px-4 md:px-8">
      <div className="w-full max-w-7xl mx-auto">
        <h2 className="text-xl md:text-2xl font-bold text-neutral-600 mb-6 tracking-tight">
          Explorá por Categoría
        </h2>

        {loading && (
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            {[1, 2, 3, 4].map((n) => (
              <div
                key={n}
                className="h-20 rounded-2xl bg-white/70 border border-neutral-100 animate-pulse"
              />
            ))}
          </div>
        )}

        {!loading && error && (
          <p className="text-xs text-neutral-500">{error}</p>
        )}

        {!loading && !error && categories.length === 0 && (
          <p className="text-xs text-neutral-400">
            Todavía no hay categorías publicadas.
          </p>
        )}

        {!loading && !error && categories.length > 0 && (
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            {categories.slice(0, 8).map((cat) => (
              <InfoCard
                key={cat.id}
                icon={getCategoryIcon(cat.slug)}
                title={cat.name}
                variant="category"
                onClick={() =>
                  navigate(`/catalogo?categorySlug=${encodeURIComponent(cat.slug)}`)
                }
              />
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
