import { useState } from "react";
import { Filter, PackageCheck } from "lucide-react";

export function FilterDropdown({
  categories = [],
  merchants = [],
  selectedCategorySlug,
  onSelectCategorySlug,
  selectedMerchantIds = [],
  onToggleMerchantId,
  onlyInStock,
  onToggleOnlyInStock,
  onClearFilters,
}) {
  const [isOpen, setIsOpen] = useState(false);

  const activeCount =
    (selectedCategorySlug ? 1 : 0) +
    selectedMerchantIds.length +
    (onlyInStock ? 1 : 0);

  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => setIsOpen((prev) => !prev)}
        className="flex items-center gap-2 px-4 py-2 bg-white border border-neutral-200 rounded-xl text-xs font-semibold text-neutral-600 shadow-xs hover:bg-primary-50/50 hover:border-primary-200 hover:text-primary-700 hover:shadow-md hover:-translate-y-0.5 transition-all duration-200 group cursor-pointer"
      >
        <Filter className="w-4 h-4 text-primary-400 group-hover:text-primary-600 transition-colors" />
        Filtros
        {activeCount > 0 && (
          <span className="px-1.5 py-0.5 text-[10px] font-bold rounded-full bg-primary-400 text-white">
            {activeCount}
          </span>
        )}
      </button>

      {isOpen && (
        <>
          <div
            onClick={() => setIsOpen(false)}
            className="fixed inset-0 z-40"
          />
          <div className="absolute right-0 lg:left-0 lg:right-auto mt-2 w-72 bg-white rounded-2xl shadow-xl border border-neutral-100 p-4 z-50 animate-in fade-in duration-200 space-y-4">
            <div className="flex items-center justify-between">
              <h4 className="text-[11px] font-bold text-neutral-400 uppercase tracking-wider">
                Filtrar por
              </h4>
              {activeCount > 0 && onClearFilters && (
                <button
                  type="button"
                  onClick={() => {
                    onClearFilters();
                    setIsOpen(false);
                  }}
                  className="text-[11px] font-semibold text-primary-500 hover:underline cursor-pointer"
                >
                  Limpiar todo
                </button>
              )}
            </div>

            <div className="space-y-1">
              <label className="text-xs font-medium text-neutral-600 block mb-1">
                Categoría
              </label>
              <select
                value={selectedCategorySlug || ""}
                onChange={(e) => onSelectCategorySlug(e.target.value)}
                className="w-full text-xs p-2 bg-neutral-50 border border-neutral-200 rounded-lg text-neutral-700 focus:outline-none focus:ring-2 focus:ring-primary-400"
              >
                <option value="">Todas las categorías</option>
                {categories.map((cat) => (
                  <option key={cat.id} value={cat.slug}>
                    {cat.name}
                  </option>
                ))}
              </select>
            </div>

            {merchants.length > 0 && (
              <div className="space-y-1.5 pt-2 border-t border-neutral-100">
                <label className="text-xs font-medium text-neutral-600 block">
                  Emprendedores
                </label>
                <div className="max-h-40 overflow-y-auto space-y-1.5 pr-1">
                  {merchants.map((merchant) => {
                    const checked = selectedMerchantIds.includes(
                      merchant.merchantId,
                    );
                    return (
                      <label
                        key={merchant.merchantId}
                        className="flex items-center gap-2 cursor-pointer text-xs text-neutral-600 select-none hover:text-neutral-800"
                      >
                        <input
                          type="checkbox"
                          checked={checked}
                          onChange={() =>
                            onToggleMerchantId(merchant.merchantId)
                          }
                          className="rounded accent-primary-400 w-3.5 h-3.5 cursor-pointer"
                        />
                        <span className="truncate">{merchant.brandName}</span>
                      </label>
                    );
                  })}
                </div>
              </div>
            )}

            <div className="pt-2 border-t border-neutral-100">
              <label className="flex items-center gap-2 cursor-pointer text-xs text-neutral-600 select-none">
                <input
                  type="checkbox"
                  checked={onlyInStock}
                  onChange={(e) => onToggleOnlyInStock(e.target.checked)}
                  className="rounded accent-primary-400 w-3.5 h-3.5 cursor-pointer"
                />
                <PackageCheck className="w-3.5 h-3.5 text-primary-400" />
                Solo con stock disponible
              </label>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
