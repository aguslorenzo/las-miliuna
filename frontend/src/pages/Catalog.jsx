import { useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { ChevronLeft, ChevronRight, X } from "lucide-react";
import { Navbar } from "../components/Navbar";
import { Footer } from "../components/Footer";
import { TopBanner } from "../components/TopBanner";
import { ProductCard } from "../components/ProductCard";
import { TrustBanner } from "../components/TrustBanner";
import { FilterDropdown } from "../components/FilterDropdown";
import { SortDropdown } from "../components/SortDropdown";
import {
  getPublicCategories,
  getPublicMerchants,
  getPublicProducts,
} from "../api/publicApi";
import { useCart } from "../context/CartContext";

const PAGE_SIZE = 12;

export function Catalog() {
  const [searchParams, setSearchParams] = useSearchParams();
  const { addItem, catalogRefreshKey } = useCart();

  const [categories, setCategories] = useState([]);
  const [merchants, setMerchants] = useState([]);
  const [productsPage, setProductsPage] = useState({
    content: [],
    number: 0,
    totalPages: 0,
    totalElements: 0,
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const categorySlug = searchParams.get("categorySlug") || "";
  const q = searchParams.get("q") || "";
  const onlyInStock = searchParams.get("onlyInStock") === "true";
  const sort = searchParams.get("sort") || "createdAt,desc";
  const page = Math.max(0, Number.parseInt(searchParams.get("page") || "0", 10) || 0);

  const merchantIdsParam = searchParams.get("merchantIds") || "";
  const selectedMerchantIds = useMemo(
    () =>
      merchantIdsParam
        .split(",")
        .map((id) => id.trim())
        .filter(Boolean),
    [merchantIdsParam],
  );

  // Load filter metadata once
  useEffect(() => {
    const controller = new AbortController();
    Promise.all([
      getPublicCategories(controller.signal),
      getPublicMerchants(controller.signal),
    ])
      .then(([cats, merchs]) => {
        setCategories(Array.isArray(cats) ? cats : []);
        setMerchants(Array.isArray(merchs) ? merchs : []);
      })
      .catch(() => {
        // Non-blocking: catalog products still load
      });

    return () => controller.abort();
  }, []);

  // Load products whenever URL filters or catalogRefreshKey change
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);

    getPublicProducts(
      {
        categorySlug: categorySlug || undefined,
        merchantIds: selectedMerchantIds,
        q: q || undefined,
        onlyInStock,
        sort,
        page,
        size: PAGE_SIZE,
      },
      controller.signal,
    )
      .then((data) => {
        setProductsPage({
          content: Array.isArray(data?.content) ? data.content : [],
          number: data?.number ?? page,
          totalPages: data?.totalPages ?? 0,
          totalElements: data?.totalElements ?? 0,
        });
      })
      .catch((err) => {
        if (err.name !== "AbortError") {
          setError(err.detail || "No pudimos cargar el catálogo.");
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      });

    return () => controller.abort();
  }, [categorySlug, selectedMerchantIds, q, onlyInStock, sort, page, catalogRefreshKey]);

  const updateParams = (updater) => {
    const next = new URLSearchParams(searchParams);
    updater(next);
    setSearchParams(next);
  };

  const handleSelectCategorySlug = (slug) => {
    updateParams((next) => {
      if (slug) {
        next.set("categorySlug", slug);
      } else {
        next.delete("categorySlug");
      }
      next.delete("page");
    });
  };

  const handleToggleMerchantId = (merchantId) => {
    updateParams((next) => {
      const set = new Set(selectedMerchantIds);
      if (set.has(merchantId)) {
        set.delete(merchantId);
      } else {
        set.add(merchantId);
      }
      const joined = Array.from(set).join(",");
      if (joined) {
        next.set("merchantIds", joined);
      } else {
        next.delete("merchantIds");
      }
      next.delete("page");
    });
  };

  const handleToggleOnlyInStock = (checked) => {
    updateParams((next) => {
      if (checked) {
        next.set("onlyInStock", "true");
      } else {
        next.delete("onlyInStock");
      }
      next.delete("page");
    });
  };

  const handleSortChange = (nextSort) => {
    updateParams((next) => {
      if (nextSort && nextSort !== "createdAt,desc") {
        next.set("sort", nextSort);
      } else {
        next.delete("sort");
      }
      next.delete("page");
    });
  };

  const handlePageChange = (nextPage) => {
    updateParams((next) => {
      if (nextPage > 0) {
        next.set("page", String(nextPage));
      } else {
        next.delete("page");
      }
    });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const handleClearFilters = () => {
    setSearchParams(new URLSearchParams());
  };

  const activeCategoryName = categories.find(
    (c) => c.slug === categorySlug,
  )?.name;
  const hasAnyFilter =
    Boolean(categorySlug) ||
    selectedMerchantIds.length > 0 ||
    Boolean(q) ||
    onlyInStock;

  return (
    <div className="min-h-screen flex flex-col bg-neutral-100/30 font-sans relative overflow-x-hidden">
      <TopBanner />
      <Navbar />

      <main className="flex-1 w-full max-w-7xl mx-auto px-4 sm:px-6 py-8">
        {/* BARRA MÓVIL */}
        <div className="lg:hidden flex items-center justify-between mb-6 pb-4 border-b border-neutral-100">
          <h1 className="font-heading text-xl font-bold text-neutral-600">
            Catálogo
          </h1>
          <div className="flex items-center gap-3">
            <FilterDropdown
              categories={categories}
              merchants={merchants}
              selectedCategorySlug={categorySlug}
              onSelectCategorySlug={handleSelectCategorySlug}
              selectedMerchantIds={selectedMerchantIds}
              onToggleMerchantId={handleToggleMerchantId}
              onlyInStock={onlyInStock}
              onToggleOnlyInStock={handleToggleOnlyInStock}
              onClearFilters={handleClearFilters}
            />
            <SortDropdown sortOrder={sort} setSortOrder={handleSortChange} />
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8">
          <section className="lg:col-span-12">
            {/* BARRA DESKTOP */}
            <div className="hidden lg:flex items-center justify-between mb-6">
              <div>
                <h1 className="font-heading text-2xl font-bold text-neutral-600 tracking-tight">
                  Catálogo de Productos
                </h1>
                {!loading && !error && (
                  <p className="text-xs text-neutral-400 mt-0.5">
                    {productsPage.totalElements}{" "}
                    {productsPage.totalElements === 1
                      ? "producto encontrado"
                      : "productos encontrados"}
                  </p>
                )}
              </div>

              <div className="flex items-center gap-3">
                <FilterDropdown
                  categories={categories}
                  merchants={merchants}
                  selectedCategorySlug={categorySlug}
                  onSelectCategorySlug={handleSelectCategorySlug}
                  selectedMerchantIds={selectedMerchantIds}
                  onToggleMerchantId={handleToggleMerchantId}
                  onlyInStock={onlyInStock}
                  onToggleOnlyInStock={handleToggleOnlyInStock}
                  onClearFilters={handleClearFilters}
                />
                <SortDropdown sortOrder={sort} setSortOrder={handleSortChange} />
              </div>
            </div>

            {/* CHIPS DE FILTROS ACTIVOS */}
            {hasAnyFilter && (
              <div className="flex flex-wrap items-center gap-2 mb-6">
                {q && (
                  <button
                    type="button"
                    onClick={() =>
                      updateParams((next) => {
                        next.delete("q");
                        next.delete("page");
                      })
                    }
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white border border-neutral-200 text-xs text-neutral-600 hover:border-primary-300 cursor-pointer"
                  >
                    Búsqueda: "{q}"
                    <X className="w-3 h-3" />
                  </button>
                )}
                {categorySlug && (
                  <button
                    type="button"
                    onClick={() => handleSelectCategorySlug("")}
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-primary-50 border border-primary-200 text-xs text-primary-700 font-medium cursor-pointer"
                  >
                    {activeCategoryName || categorySlug}
                    <X className="w-3 h-3" />
                  </button>
                )}
                {selectedMerchantIds.map((id) => {
                  const m = merchants.find((item) => item.merchantId === id);
                  return (
                    <button
                      key={id}
                      type="button"
                      onClick={() => handleToggleMerchantId(id)}
                      className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-secondary-purple-100 border border-neutral-200 text-xs text-neutral-700 font-medium cursor-pointer"
                    >
                      {m?.brandName || "Emprendedor"}
                      <X className="w-3 h-3" />
                    </button>
                  );
                })}
                {onlyInStock && (
                  <button
                    type="button"
                    onClick={() => handleToggleOnlyInStock(false)}
                    className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white border border-neutral-200 text-xs text-neutral-600 cursor-pointer"
                  >
                    Solo con stock
                    <X className="w-3 h-3" />
                  </button>
                )}
                <button
                  type="button"
                  onClick={handleClearFilters}
                  className="text-xs font-semibold text-primary-500 hover:underline ml-1 cursor-pointer"
                >
                  Limpiar filtros
                </button>
              </div>
            )}

            {/* ESTADOS DE CARGA / ERROR / VACÍO */}
            {loading && (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
                {[1, 2, 3, 4, 5, 6, 7, 8].map((n) => (
                  <div
                    key={n}
                    className="h-80 rounded-2xl bg-white border border-neutral-100 animate-pulse"
                  />
                ))}
              </div>
            )}

            {!loading && error && (
              <div className="bg-white border border-red-100 rounded-2xl p-8 text-center space-y-2">
                <p className="font-heading text-sm font-bold text-neutral-700">
                  No pudimos cargar el catálogo
                </p>
                <p className="text-xs text-neutral-500">{error}</p>
              </div>
            )}

            {!loading && !error && productsPage.content.length === 0 && (
              <div className="bg-white border border-neutral-100 rounded-2xl p-10 text-center space-y-3">
                <p className="font-heading text-base font-bold text-neutral-700">
                  No encontramos productos con esos filtros
                </p>
                <p className="text-xs text-neutral-400">
                  Probá limpiar algún filtro o buscar con otro término.
                </p>
                {hasAnyFilter && (
                  <button
                    type="button"
                    onClick={handleClearFilters}
                    className="px-4 py-2 rounded-xl bg-primary-400 hover:bg-primary-500 text-white text-xs font-bold cursor-pointer"
                  >
                    Ver todos los productos
                  </button>
                )}
              </div>
            )}

            {/* GRILLA DE PRODUCTOS */}
            {!loading && !error && productsPage.content.length > 0 && (
              <>
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
                  {productsPage.content.map((product) => (
                    <ProductCard
                      key={product.id}
                      product={product}
                      onAddToCart={(item) => addItem(item)}
                    />
                  ))}
                </div>

                {/* PAGINACIÓN */}
                {productsPage.totalPages > 1 && (
                  <div className="mt-10 flex items-center justify-center gap-3">
                    <button
                      type="button"
                      disabled={productsPage.number <= 0}
                      onClick={() => handlePageChange(productsPage.number - 1)}
                      className="inline-flex items-center gap-1 px-3.5 py-2 rounded-xl bg-white border border-neutral-200 text-xs font-semibold text-neutral-600 hover:border-primary-300 disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
                    >
                      <ChevronLeft className="w-4 h-4" />
                      Anterior
                    </button>
                    <span className="text-xs font-semibold text-neutral-500">
                      Página {productsPage.number + 1} de{" "}
                      {productsPage.totalPages}
                    </span>
                    <button
                      type="button"
                      disabled={productsPage.number + 1 >= productsPage.totalPages}
                      onClick={() => handlePageChange(productsPage.number + 1)}
                      className="inline-flex items-center gap-1 px-3.5 py-2 rounded-xl bg-white border border-neutral-200 text-xs font-semibold text-neutral-600 hover:border-primary-300 disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
                    >
                      Siguiente
                      <ChevronRight className="w-4 h-4" />
                    </button>
                  </div>
                )}
              </>
            )}
          </section>
        </div>
      </main>

      <TrustBanner />
      <Footer />
    </div>
  );
}
