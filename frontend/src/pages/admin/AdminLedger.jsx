import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Wallet,
  Download,
  SlidersHorizontal,
  RefreshCw,
  Loader2,
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Search,
  Banknote,
} from "lucide-react";
import {
  getLedgerBalances,
  getMerchantLedger,
  exportMerchantLedgerCsv,
} from "../../api/adminApi";
import { formatArs } from "../../utils/formatters";
import { formatDateTimeAr, slugifyFilenamePart } from "../../utils/dateAr";
import { PayoutModal } from "../../components/admin/PayoutModal";
import { ManualAdjustmentModal } from "../../components/admin/ManualAdjustmentModal";

const PAGE_SIZE = 20;

const ENTRY_TYPE_OPTIONS = [
  { value: "", label: "Todos los movimientos" },
  { value: "SALE_CREDIT", label: "Crédito por venta" },
  { value: "PAYOUT_DEBIT", label: "Liquidación / Pago" },
  { value: "SALE_REVERSAL", label: "Reversa por anulación" },
  { value: "MANUAL_ADJUSTMENT", label: "Ajuste manual" },
];

const ENTRY_TYPE_META = {
  SALE_CREDIT: {
    label: "Venta",
    cls: "bg-accent-green-100 text-accent-green-700 border-accent-green-200",
  },
  PAYOUT_DEBIT: {
    label: "Liquidación",
    cls: "bg-primary-100 text-primary-600 border-primary-200",
  },
  SALE_REVERSAL: {
    label: "Reversa",
    cls: "bg-accent-red-100 text-accent-red-700 border-accent-red-200",
  },
  MANUAL_ADJUSTMENT: {
    label: "Ajuste manual",
    cls: "bg-accent-yellow-100 text-accent-yellow-700 border-accent-yellow-300",
  },
};

export function AdminLedger() {
  // Master: balances
  const [balances, setBalances] = useState([]);
  const [loadingBalances, setLoadingBalances] = useState(true);
  const [balancesError, setBalancesError] = useState("");
  const [merchantSearch, setMerchantSearch] = useState("");
  const [selectedMerchantId, setSelectedMerchantId] = useState("");

  // Detail: statement
  const [statement, setStatement] = useState(null);
  const [loadingStatement, setLoadingStatement] = useState(false);
  const [statementError, setStatementError] = useState("");
  const [entryTypeFilter, setEntryTypeFilter] = useState("");
  const [fromFilter, setFromFilter] = useState("");
  const [toFilter, setToFilter] = useState("");
  const [page, setPage] = useState(0);

  // Actions
  const [payoutModalOpen, setPayoutModalOpen] = useState(false);
  const [adjustmentModalOpen, setAdjustmentModalOpen] = useState(false);
  const [exportingCsv, setExportingCsv] = useState(false);
  const [toast, setToast] = useState("");

  const showToast = (msg) => {
    setToast(msg);
    setTimeout(() => {
      setToast((curr) => (curr === msg ? "" : curr));
    }, 3500);
  };

  const loadBalances = useCallback(async () => {
    setLoadingBalances(true);
    setBalancesError("");
    try {
      const data = await getLedgerBalances();
      const list = Array.isArray(data) ? data : [];
      setBalances(list);
      setSelectedMerchantId((prev) => {
        if (prev && list.some((b) => b.merchantId === prev)) {
          return prev;
        }
        const firstWithDebt = list.find((b) => Number(b.currentBalance) > 0);
        return firstWithDebt?.merchantId || list[0]?.merchantId || "";
      });
    } catch (err) {
      setBalancesError(err?.detail || "No pudimos cargar los saldos de cuenta corriente.");
    } finally {
      setLoadingBalances(false);
    }
  }, []);

  useEffect(() => {
    loadBalances();
  }, [loadBalances]);

  const loadStatement = useCallback(async () => {
    if (!selectedMerchantId) {
      setStatement(null);
      return;
    }
    setLoadingStatement(true);
    setStatementError("");
    try {
      const data = await getMerchantLedger(selectedMerchantId, {
        entryType: entryTypeFilter || undefined,
        from: fromFilter || undefined,
        to: toFilter || undefined,
        page,
        size: PAGE_SIZE,
      });
      setStatement(data);
    } catch (err) {
      setStatementError(err?.detail || "No pudimos cargar el extracto del emprendedor.");
    } finally {
      setLoadingStatement(false);
    }
  }, [selectedMerchantId, entryTypeFilter, fromFilter, toFilter, page]);

  useEffect(() => {
    loadStatement();
  }, [loadStatement]);

  const handleSelectMerchant = (merchantId) => {
    if (merchantId === selectedMerchantId) return;
    setSelectedMerchantId(merchantId);
    setPage(0);
  };

  const selectedBalance = useMemo(
    () => balances.find((b) => b.merchantId === selectedMerchantId) || null,
    [balances, selectedMerchantId]
  );

  const filteredBalances = useMemo(() => {
    const q = merchantSearch.trim().toLowerCase();
    if (!q) return balances;
    return balances.filter(
      (b) =>
        (b.merchantDisplayName || "").toLowerCase().includes(q) ||
        (b.skuPrefix || "").toLowerCase().includes(q)
    );
  }, [balances, merchantSearch]);

  const totalDebtArs = useMemo(
    () =>
      balances.reduce(
        (acc, b) => acc + Math.max(0, Number(b.currentBalance || 0)),
        0
      ),
    [balances]
  );

  const handleRefreshAll = () => {
    loadBalances();
    loadStatement();
  };

  const handleMutationSuccess = (msg) => {
    showToast(msg);
    loadBalances();
    loadStatement();
  };

  const handleExportCsv = async () => {
    if (!selectedMerchantId || exportingCsv) return;
    setExportingCsv(true);
    setStatementError("");
    try {
      const { blob } = await exportMerchantLedgerCsv(selectedMerchantId, {
        from: fromFilter || undefined,
        to: toFilter || undefined,
      });
      const brandSlug = slugifyFilenamePart(
        selectedBalance?.merchantDisplayName || statement?.merchantDisplayName,
        "emprendedor"
      );
      const filename = `extracto-${brandSlug}.csv`;
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      window.URL.revokeObjectURL(url);
      showToast(`Extracto descargado: ${filename}`);
    } catch (err) {
      setStatementError(err?.detail || "No pudimos descargar el extracto CSV.");
    } finally {
      setExportingCsv(false);
    }
  };

  const activeCurrentBalance = Number(
    statement?.currentBalance ?? selectedBalance?.currentBalance ?? 0
  );

  return (
    <div className="space-y-5">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
        <div>
          <h1 className="font-heading text-2xl font-bold text-neutral-700 flex items-center gap-2">
            <Wallet className="w-6 h-6 text-primary-500" />
            Cuenta Corriente y Liquidaciones
          </h1>
          <p className="text-xs sm:text-sm text-neutral-400 mt-0.5">
            Consultá saldos pendientes por emprendedor, registrá liquidaciones y exportá extractos CSV.
          </p>
        </div>

        <div className="flex items-center gap-2.5">
          <div className="px-3.5 py-2 rounded-xl bg-white border border-neutral-100 shadow-2xs text-right">
            <span className="text-[11px] text-neutral-400 block">Deuda total consolidada</span>
            <strong className="font-heading text-base font-bold text-primary-600">
              {formatArs(totalDebtArs)}
            </strong>
          </div>

          <button
            type="button"
            onClick={handleRefreshAll}
            disabled={loadingBalances || loadingStatement}
            className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl text-xs font-semibold text-neutral-600 bg-white border border-neutral-200 hover:bg-neutral-50 transition-colors cursor-pointer"
          >
            <RefreshCw
              className={`w-3.5 h-3.5 ${loadingBalances || loadingStatement ? "animate-spin" : ""}`}
            />
            Actualizar
          </button>
        </div>
      </div>

      {toast && (
        <div className="px-4 py-2.5 rounded-xl bg-accent-green-100 border border-accent-green-200 text-accent-green-800 text-xs font-semibold flex items-center gap-2">
          <CheckCircle2 className="w-4 h-4 text-accent-green-600 shrink-0" />
          <span>{toast}</span>
        </div>
      )}

      {balancesError && (
        <div
          role="alert"
          className="p-4 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
        >
          <AlertCircle className="w-4 h-4 shrink-0" />
          <span>{balancesError}</span>
        </div>
      )}

      {/* Master-detail layout */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* Master list: Merchant Balances */}
        <section className="lg:col-span-4 bg-white rounded-2xl border border-neutral-100 shadow-2xs overflow-hidden">
          <div className="p-3.5 border-b border-neutral-100 space-y-2.5">
            <div className="flex items-center justify-between">
              <h2 className="text-xs font-bold uppercase tracking-wider text-neutral-500">
                Emprendedores ({balances.length})
              </h2>
            </div>
            <div className="relative">
              <Search className="w-3.5 h-3.5 text-neutral-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={merchantSearch}
                onChange={(e) => setMerchantSearch(e.target.value)}
                placeholder="Buscar marca o prefijo..."
                className="w-full pl-8 pr-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
              />
            </div>
          </div>

          {loadingBalances && balances.length === 0 ? (
            <div className="py-14 flex flex-col items-center justify-center text-neutral-400 gap-2">
              <Loader2 className="w-5 h-5 animate-spin text-primary-400" />
              <span className="text-xs">Cargando saldos...</span>
            </div>
          ) : filteredBalances.length === 0 ? (
            <div className="py-12 px-4 text-center text-xs text-neutral-400">
              No se encontraron emprendedores.
            </div>
          ) : (
            <ul className="divide-y divide-neutral-100 max-h-[65vh] overflow-y-auto">
              {filteredBalances.map((b) => {
                const isSelected = b.merchantId === selectedMerchantId;
                const bal = Number(b.currentBalance || 0);
                return (
                  <li key={b.merchantId}>
                    <button
                      type="button"
                      onClick={() => handleSelectMerchant(b.merchantId)}
                      className={`w-full text-left px-4 py-3 transition-colors cursor-pointer ${
                        isSelected
                          ? "bg-primary-100/50 border-l-4 border-primary-400"
                          : "hover:bg-neutral-50 border-l-4 border-transparent"
                      }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="text-sm font-bold text-neutral-800 truncate">
                              {b.merchantDisplayName}
                            </span>
                            {!b.isActive && (
                              <span className="text-[10px] font-semibold px-1.5 py-0.5 rounded bg-neutral-100 text-neutral-500">
                                Inactivo
                              </span>
                            )}
                          </div>
                          <span className="text-[11px] font-mono text-neutral-400">
                            {b.skuPrefix}
                          </span>
                        </div>

                        <div className="text-right shrink-0">
                          <span
                            className={`font-heading text-sm font-bold block ${
                              bal > 0
                                ? "text-primary-600"
                                : bal < 0
                                ? "text-accent-red-600"
                                : "text-neutral-500"
                            }`}
                          >
                            {formatArs(bal)}
                          </span>
                          <span className="text-[10px] text-neutral-400">
                            Mes: {formatArs(b.currentMonthCredited)}
                          </span>
                        </div>
                      </div>
                    </button>
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        {/* Detail panel: Selected Merchant Statement */}
        <section className="lg:col-span-8 bg-white rounded-2xl border border-neutral-100 shadow-2xs overflow-hidden">
          {!selectedBalance ? (
            <div className="py-20 text-center text-neutral-400 text-sm">
              Seleccioná un emprendedor para ver su extracto de cuenta corriente.
            </div>
          ) : (
            <>
              {/* Merchant summary & action buttons */}
              <div className="p-5 border-b border-neutral-100 space-y-4">
                <div className="flex flex-col sm:flex-row sm:items-start sm:justify-between gap-3">
                  <div>
                    <h2 className="font-heading text-lg font-bold text-neutral-800">
                      {selectedBalance.merchantDisplayName}
                    </h2>
                    <p className="text-xs text-neutral-400">
                      Prefijo <span className="font-mono">{selectedBalance.skuPrefix}</span>
                      {selectedBalance.lastPayoutAt
                        ? ` · Última liquidación: ${formatDateTimeAr(selectedBalance.lastPayoutAt)}`
                        : " · Sin liquidaciones registradas"}
                    </p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      disabled={activeCurrentBalance <= 0}
                      onClick={() => setPayoutModalOpen(true)}
                      title={
                        activeCurrentBalance <= 0
                          ? "El emprendedor no tiene saldo positivo pendiente para liquidar"
                          : "Registrar un pago/liquidación"
                      }
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-bold text-white bg-accent-green-600 hover:bg-accent-green-700 disabled:opacity-40 disabled:cursor-not-allowed transition-colors cursor-pointer"
                    >
                      <Banknote className="w-4 h-4" />
                      Registrar Pago / Liquidación
                    </button>

                    <button
                      type="button"
                      onClick={() => setAdjustmentModalOpen(true)}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-neutral-700 bg-neutral-100 hover:bg-neutral-200 transition-colors cursor-pointer"
                    >
                      <SlidersHorizontal className="w-3.5 h-3.5" />
                      Registrar ajuste manual
                    </button>

                    <button
                      type="button"
                      disabled={exportingCsv}
                      onClick={handleExportCsv}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold text-primary-600 bg-primary-100/60 hover:bg-primary-100 disabled:opacity-50 transition-colors cursor-pointer"
                    >
                      {exportingCsv ? (
                        <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      ) : (
                        <Download className="w-3.5 h-3.5" />
                      )}
                      Descargar Extracto (CSV)
                    </button>
                  </div>
                </div>

                {/* KPI mini strip */}
                <div className="grid grid-cols-3 gap-3">
                  <div className="p-3 rounded-xl bg-primary-100/30 border border-primary-200/60">
                    <span className="text-[11px] text-neutral-500 block">Saldo pendiente</span>
                    <strong className="font-heading text-lg font-bold text-primary-600">
                      {formatArs(activeCurrentBalance)}
                    </strong>
                  </div>
                  <div className="p-3 rounded-xl bg-neutral-50 border border-neutral-100">
                    <span className="text-[11px] text-neutral-500 block">Acreditado este mes</span>
                    <strong className="font-heading text-lg font-bold text-neutral-800">
                      {formatArs(selectedBalance.currentMonthCredited)}
                    </strong>
                  </div>
                  <div className="p-3 rounded-xl bg-neutral-50 border border-neutral-100">
                    <span className="text-[11px] text-neutral-500 block">Total liquidado</span>
                    <strong className="font-heading text-lg font-bold text-neutral-800">
                      {formatArs(selectedBalance.totalPaidOut)}
                    </strong>
                  </div>
                </div>

                {/* Statement filters */}
                <div className="grid grid-cols-1 sm:grid-cols-12 gap-2.5 pt-1">
                  <div className="sm:col-span-5">
                    <select
                      value={entryTypeFilter}
                      onChange={(e) => {
                        setEntryTypeFilter(e.target.value);
                        setPage(0);
                      }}
                      aria-label="Filtrar por tipo de movimiento"
                      className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 bg-white focus:outline-none focus:border-primary-400"
                    >
                      {ENTRY_TYPE_OPTIONS.map((opt) => (
                        <option key={opt.value} value={opt.value}>
                          {opt.label}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="sm:col-span-3">
                    <input
                      type="date"
                      value={fromFilter}
                      onChange={(e) => {
                        setFromFilter(e.target.value);
                        setPage(0);
                      }}
                      aria-label="Desde"
                      className="w-full px-2.5 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                    />
                  </div>
                  <div className="sm:col-span-3">
                    <input
                      type="date"
                      value={toFilter}
                      onChange={(e) => {
                        setToFilter(e.target.value);
                        setPage(0);
                      }}
                      aria-label="Hasta"
                      className="w-full px-2.5 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
                    />
                  </div>
                  <div className="sm:col-span-1 flex items-center justify-end">
                    {(entryTypeFilter || fromFilter || toFilter) && (
                      <button
                        type="button"
                        onClick={() => {
                          setEntryTypeFilter("");
                          setFromFilter("");
                          setToFilter("");
                          setPage(0);
                        }}
                        className="text-xs font-semibold text-primary-500 hover:text-primary-600 cursor-pointer"
                      >
                        Limpiar
                      </button>
                    )}
                  </div>
                </div>
              </div>

              {statementError && (
                <div
                  role="alert"
                  className="m-4 p-3.5 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-700 text-xs flex items-center gap-2"
                >
                  <AlertCircle className="w-4 h-4 shrink-0" />
                  <span>{statementError}</span>
                </div>
              )}

              {/* Entries table */}
              {loadingStatement && !statement ? (
                <div className="py-16 flex flex-col items-center justify-center text-neutral-400 gap-2">
                  <Loader2 className="w-5 h-5 animate-spin text-primary-400" />
                  <span className="text-xs">Cargando movimientos...</span>
                </div>
              ) : (statement?.content || []).length === 0 ? (
                <div className="py-16 text-center text-neutral-400 space-y-1">
                  <p className="text-sm font-semibold text-neutral-600">
                    Sin movimientos para mostrar
                  </p>
                  <p className="text-xs">
                    No hay registros en el libro mayor para los filtros aplicados.
                  </p>
                </div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-xs">
                    <thead className="bg-neutral-50/80 text-neutral-500 border-b border-neutral-100">
                      <tr>
                        <th className="px-4 py-3 font-bold">Fecha</th>
                        <th className="px-4 py-3 font-bold">Tipo</th>
                        <th className="px-4 py-3 font-bold">Detalle</th>
                        <th className="px-4 py-3 font-bold text-right">Monto</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-neutral-100">
                      {statement.content.map((entry) => {
                        const meta = ENTRY_TYPE_META[entry.entryType] || {
                          label: entry.entryType,
                          cls: "bg-neutral-100 text-neutral-600 border-neutral-200",
                        };
                        const amt = Number(entry.amount || 0);
                        return (
                          <tr key={entry.id} className="hover:bg-neutral-50/60">
                            <td className="px-4 py-3 text-neutral-500 whitespace-nowrap">
                              {formatDateTimeAr(entry.createdAt)}
                            </td>
                            <td className="px-4 py-3 whitespace-nowrap">
                              <span
                                className={`inline-block px-2 py-0.5 rounded-full text-[11px] font-bold border ${meta.cls}`}
                              >
                                {meta.label}
                              </span>
                            </td>
                            <td className="px-4 py-3 text-neutral-700 leading-relaxed">
                              {entry.description}
                            </td>
                            <td
                              className={`px-4 py-3 text-right font-bold whitespace-nowrap ${
                                amt >= 0 ? "text-accent-green-700" : "text-accent-red-600"
                              }`}
                            >
                              {amt > 0 ? `+${formatArs(amt)}` : formatArs(amt)}
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}

              {/* Pagination */}
              {statement && statement.totalPages > 1 && (
                <div className="px-4 py-3 border-t border-neutral-100 flex items-center justify-between text-xs text-neutral-500">
                  <span>
                    Página {statement.page + 1} de {statement.totalPages} ({statement.totalElements}{" "}
                    movimientos)
                  </span>
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      disabled={statement.page <= 0 || loadingStatement}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
                    >
                      <ChevronLeft className="w-3.5 h-3.5" />
                      Anterior
                    </button>
                    <button
                      type="button"
                      disabled={statement.page + 1 >= statement.totalPages || loadingStatement}
                      onClick={() => setPage((p) => p + 1)}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg border border-neutral-200 bg-white hover:bg-neutral-50 disabled:opacity-40 cursor-pointer"
                    >
                      Siguiente
                      <ChevronRight className="w-3.5 h-3.5" />
                    </button>
                  </div>
                </div>
              )}
            </>
          )}
        </section>
      </div>

      {/* Modals */}
      <PayoutModal
        open={payoutModalOpen}
        merchant={
          selectedBalance
            ? { ...selectedBalance, currentBalance: activeCurrentBalance }
            : null
        }
        onClose={() => setPayoutModalOpen(false)}
        onSuccess={() => handleMutationSuccess("Liquidación registrada y saldos actualizados.")}
      />

      <ManualAdjustmentModal
        open={adjustmentModalOpen}
        merchant={
          selectedBalance
            ? { ...selectedBalance, currentBalance: activeCurrentBalance }
            : null
        }
        onClose={() => setAdjustmentModalOpen(false)}
        onSuccess={() => handleMutationSuccess("Ajuste manual registrado y saldos actualizados.")}
      />
    </div>
  );
}
