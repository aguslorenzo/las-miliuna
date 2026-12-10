import { useState } from "react";
import { ArrowUpDown, Check } from "lucide-react";

const SORT_OPTIONS = [
  { value: "createdAt,desc", label: "Más recientes" },
  { value: "unitPrice,asc", label: "Menor a mayor precio" },
  { value: "unitPrice,desc", label: "Mayor a menor precio" },
  { value: "name,asc", label: "Nombre (A - Z)" },
];

export function SortDropdown({ sortOrder, setSortOrder }) {
  const [isOpen, setIsOpen] = useState(false);

  const currentSort = sortOrder || "createdAt,desc";

  const handleSelect = (order) => {
    setSortOrder(order);
    setIsOpen(false);
  };

  return (
    <div className="relative">
      <button
        type="button"
        onClick={() => setIsOpen((prev) => !prev)}
        className="flex items-center gap-2 px-4 py-2 bg-white border border-neutral-200 rounded-xl text-xs font-semibold text-neutral-600 shadow-xs hover:bg-primary-50/50 hover:border-primary-200 hover:text-primary-700 hover:shadow-md hover:-translate-y-0.5 transition-all duration-200 group cursor-pointer"
      >
        <ArrowUpDown className="w-4 h-4 text-primary-400 group-hover:text-primary-600 transition-colors" />
        Ordenar por
      </button>

      {isOpen && (
        <>
          <div
            onClick={() => setIsOpen(false)}
            className="fixed inset-0 z-40"
          />
          <div className="absolute right-0 mt-2 w-52 bg-white rounded-2xl shadow-xl border border-neutral-100 p-2 z-50 animate-in fade-in duration-200">
            <h4 className="text-[11px] font-bold text-neutral-400 uppercase tracking-wider px-3 py-1.5">
              Ordenar por
            </h4>

            {SORT_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                type="button"
                onClick={() => handleSelect(opt.value)}
                className={`w-full flex items-center justify-between px-3 py-2 text-xs rounded-xl transition-colors cursor-pointer ${
                  currentSort === opt.value
                    ? "bg-primary-50 text-primary-700 font-bold"
                    : "text-neutral-600 hover:bg-neutral-50"
                }`}
              >
                {opt.label}
                {currentSort === opt.value && (
                  <Check className="w-3.5 h-3.5 text-primary-500" />
                )}
              </button>
            ))}
          </div>
        </>
      )}
    </div>
  );
}
