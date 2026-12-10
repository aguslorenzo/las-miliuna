import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Search,
  Plus,
  Pencil,
  Loader2,
  AlertCircle,
  CheckCircle2,
  Phone,
  Mail,
  MapPin,
} from "lucide-react";
import { listAdminMerchants } from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { MerchantFormModal } from "../../components/admin/MerchantFormModal";

export function AdminMerchants() {
  const [merchants, setMerchants] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [toast, setToast] = useState("");

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("all");

  const [modalOpen, setModalOpen] = useState(false);
  const [editingMerchant, setEditingMerchant] = useState(null);

  const loadMerchants = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const data = await listAdminMerchants();
      setMerchants(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.detail || "No pudimos cargar el listado de emprendedores.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadMerchants();
  }, [loadMerchants]);

  const showToast = (msg) => {
    setToast(msg);
    setTimeout(() => {
      setToast((curr) => (curr === msg ? "" : curr));
    }, 3500);
  };

  const filteredMerchants = useMemo(() => {
    const q = search
      .trim()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLowerCase();

    return merchants.filter((m) => {
      if (statusFilter === "active" && !m.isActive) return false;
      if (statusFilter === "inactive" && m.isActive) return false;
      if (!q) return true;

      const haystack = [
        m.brandName,
        m.skuPrefix,
        m.contactPhone,
        m.contactEmail,
        m.location,
        m.instagramHandle,
      ]
        .filter(Boolean)
        .join(" ")
        .normalize("NFD")
        .replace(/[\u0300-\u036f]/g, "")
        .toLowerCase();

      return haystack.includes(q);
    });
  }, [merchants, search, statusFilter]);

  const handleSaved = (saved, isEdit) => {
    if (isEdit) {
      setMerchants((prev) =>
        prev.map((m) => (m.merchantId === saved.merchantId ? saved : m))
      );
      showToast(`Emprendedor "${saved.brandName}" actualizado.`);
    } else {
      setMerchants((prev) => [saved, ...prev]);
      showToast(`Emprendedor "${saved.brandName}" creado (${saved.skuPrefix}).`);
    }
  };

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700">
            Emprendedores
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Gestioná marcas, prefijos SKU, comisiones, alquiler mensual y su perfil público en la tienda.
          </p>
        </div>

        <button
          type="button"
          onClick={() => {
            setEditingMerchant(null);
            setModalOpen(true);
          }}
          className="inline-flex items-center justify-center gap-1.5 px-4 py-2.5 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 transition-colors cursor-pointer shrink-0"
        >
          <Plus className="w-4 h-4" />
          Nuevo Emprendedor
        </button>
      </div>

      {/* Feedback */}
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
          className="flex items-start gap-2 px-4 py-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs"
        >
          <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
          <span>{error}</span>
        </div>
      )}

      {/* Search & Status filter */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-4 flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
        <div className="relative flex-1">
          <Search className="w-4 h-4 text-neutral-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Buscar por marca, prefijo SKU, teléfono o email..."
            className="w-full pl-9 pr-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
          />
        </div>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          aria-label="Filtrar por estado"
          className="px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400 sm:w-44"
        >
          <option value="all">Estado: Todos</option>
          <option value="active">Activos</option>
          <option value="inactive">Inactivos</option>
        </select>
      </div>

      {/* Table */}
      <div className="bg-white rounded-2xl border border-neutral-100 shadow-xs overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse min-w-[780px]">
            <thead>
              <tr className="bg-neutral-50/80 border-b border-neutral-100 text-[11px] uppercase tracking-wider text-neutral-400">
                <th className="py-3 px-4 font-bold">Marca</th>
                <th className="py-3 px-3 font-bold">Prefijo SKU</th>
                <th className="py-3 px-3 font-bold">Comisión</th>
                <th className="py-3 px-3 font-bold">Alquiler mensual</th>
                <th className="py-3 px-3 font-bold">Contacto</th>
                <th className="py-3 px-3 font-bold">Estado</th>
                <th className="py-3 px-4 font-bold text-right">Acciones</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-neutral-100 text-xs">
              {loading ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-neutral-400">
                    <span className="inline-flex items-center gap-2">
                      <Loader2 className="w-4 h-4 animate-spin text-primary-400" />
                      Cargando emprendedores...
                    </span>
                  </td>
                </tr>
              ) : filteredMerchants.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-neutral-400">
                    No se encontraron emprendedores con esos filtros.
                  </td>
                </tr>
              ) : (
                filteredMerchants.map((merchant) => (
                  <tr key={merchant.merchantId} className="hover:bg-neutral-50/70 transition-colors">
                    <td className="py-3 px-4">
                      <div className="flex items-center gap-3">
                        {merchant.coverImageUrl ? (
                          <img
                            src={merchant.coverImageUrl}
                            alt={merchant.brandName}
                            className="w-9 h-9 rounded-lg object-cover border border-neutral-200 shrink-0"
                          />
                        ) : (
                          <div className="w-9 h-9 rounded-lg bg-primary-100 text-primary-600 font-heading font-bold text-xs flex items-center justify-center shrink-0">
                            {merchant.skuPrefix?.slice(0, 2) ||
                              merchant.brandName?.slice(0, 2)?.toUpperCase()}
                          </div>
                        )}
                        <div className="min-w-0">
                          <p className="font-bold text-neutral-700 truncate">
                            {merchant.brandName}
                          </p>
                          {(merchant.location || merchant.instagramHandle) && (
                            <p className="text-[11px] text-neutral-400 flex items-center gap-1.5 truncate">
                              {merchant.location && (
                                <span className="inline-flex items-center gap-0.5">
                                  <MapPin className="w-3 h-3 text-primary-400" />
                                  {merchant.location}
                                </span>
                              )}
                              {merchant.instagramHandle && (
                                <span className="text-primary-500 font-medium">
                                  {merchant.instagramHandle.startsWith("@")
                                    ? merchant.instagramHandle
                                    : `@${merchant.instagramHandle}`}
                                </span>
                              )}
                            </p>
                          )}
                        </div>
                      </div>
                    </td>

                    <td className="py-3 px-3">
                      <span className="px-2 py-0.5 rounded-md bg-neutral-100 font-mono font-bold text-neutral-600">
                        {merchant.skuPrefix}
                      </span>
                    </td>

                    <td className="py-3 px-3 font-semibold text-neutral-700">
                      {Number(merchant.commissionPercentage ?? 0)}%
                    </td>

                    <td className="py-3 px-3">
                      <p className="font-semibold text-neutral-700">
                        {formatArs(merchant.monthlySpaceFee ?? 0)}
                      </p>
                      {merchant.feeDueDay && (
                        <p className="text-[11px] text-neutral-400">
                          Vence día {merchant.feeDueDay}
                        </p>
                      )}
                    </td>

                    <td className="py-3 px-3 text-neutral-500 space-y-0.5">
                      {merchant.contactPhone && (
                        <p className="flex items-center gap-1">
                          <Phone className="w-3 h-3 text-neutral-400 shrink-0" />
                          <span>{merchant.contactPhone}</span>
                        </p>
                      )}
                      {merchant.contactEmail && (
                        <p className="flex items-center gap-1 truncate max-w-[180px]">
                          <Mail className="w-3 h-3 text-neutral-400 shrink-0" />
                          <span className="truncate">{merchant.contactEmail}</span>
                        </p>
                      )}
                      {!merchant.contactPhone && !merchant.contactEmail && (
                        <span className="text-neutral-300">—</span>
                      )}
                    </td>

                    <td className="py-3 px-3">
                      <span
                        className={`inline-flex px-2.5 py-0.5 rounded-full text-[11px] font-bold ${
                          merchant.isActive
                            ? "bg-accent-green-100 text-accent-green-700"
                            : "bg-neutral-100 text-neutral-500"
                        }`}
                      >
                        {merchant.isActive ? "Activo" : "Inactivo"}
                      </span>
                    </td>

                    <td className="py-3 px-4 text-right">
                      <button
                        type="button"
                        onClick={() => {
                          setEditingMerchant(merchant);
                          setModalOpen(true);
                        }}
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-semibold text-neutral-600 hover:text-primary-600 hover:bg-primary-50 transition-colors cursor-pointer"
                      >
                        <Pencil className="w-3.5 h-3.5" />
                        Editar
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <MerchantFormModal
        open={modalOpen}
        merchant={editingMerchant}
        onClose={() => {
          setModalOpen(false);
          setEditingMerchant(null);
        }}
        onSaved={handleSaved}
      />
    </div>
  );
}
