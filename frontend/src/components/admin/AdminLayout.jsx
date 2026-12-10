import { useState } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import {
  Menu,
  X,
  LayoutDashboard,
  ScanBarcode,
  ShoppingBag,
  Package,
  Store,
  Wallet,
  Truck,
  ExternalLink,
  LogOut,
  User as UserIcon,
  Loader2,
  AlertCircle,
} from "lucide-react";
import { useAuth } from "../../context/AuthContext";
import { useStoreStatus } from "../../context/StoreStatusContext";
import { updateOperationalMode } from "../../api/adminApi";

const NAV_ITEMS = [
  { to: "/admin", label: "Panel de control", icon: LayoutDashboard, end: true },
  { to: "/admin/pos", label: "Caja POS", icon: ScanBarcode },
  { to: "/admin/ordenes", label: "Órdenes", icon: ShoppingBag },
  { to: "/admin/catalogo", label: "Catálogo y CSV", icon: Package },
  { to: "/admin/emprendedores", label: "Emprendedores", icon: Store },
  { to: "/admin/cuenta-corriente", label: "Cuenta Corriente", icon: Wallet },
  { to: "/admin/envios", label: "Zonas de Envío", icon: Truck },
];

export function AdminLayout() {
  const { user, logout } = useAuth();
  const { isWebPaused, setStoreStatus } = useStoreStatus();
  const navigate = useNavigate();

  const [sidebarOpenDesktop, setSidebarOpenDesktop] = useState(true);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [switchingMode, setSwitchingMode] = useState(false);
  const [modeError, setModeError] = useState("");

  const handleToggleSidebar = () => {
    if (window.innerWidth < 1024) {
      setMobileMenuOpen((prev) => !prev);
    } else {
      setSidebarOpenDesktop((prev) => !prev);
    }
  };

  const handleToggleOperationalMode = async () => {
    if (switchingMode) {
      return;
    }
    const nextMode = isWebPaused ? "ONLINE_OPEN" : "POS_OPEN_WEB_PAUSED";
    setSwitchingMode(true);
    setModeError("");

    try {
      const updated = await updateOperationalMode(nextMode);
      setStoreStatus(updated);
    } catch (err) {
      setModeError(
        err?.detail || "No pudimos actualizar el modo operativo de la tienda."
      );
    } finally {
      setSwitchingMode(false);
    }
  };

  const handleLogout = () => {
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <div className="min-h-screen flex flex-col bg-neutral-100/40 font-sans text-neutral-700">
      {/* Topbar */}
      <header className="sticky top-0 z-30 h-16 bg-primary-400 text-white shadow-sm">
        <div className="h-full px-3 sm:px-5 flex items-center justify-between gap-2 sm:gap-4">
          <div className="flex items-center gap-2 sm:gap-3 min-w-0">
            <button
              type="button"
              onClick={handleToggleSidebar}
              aria-label="Alternar menú de navegación"
              className="p-2 rounded-xl hover:bg-primary-500 active:bg-primary-600 transition-colors cursor-pointer shrink-0"
            >
              <Menu className="w-5 h-5" />
            </button>

            <Link to="/admin" className="flex items-center gap-2 shrink-0">
              <img
                src="/assets/las-miliuna.png"
                alt="Las Mili y Una"
                className="h-9 sm:h-10 w-auto object-contain"
              />
            </Link>
          </div>

          {/* Operational mode quick switch */}
          <div className="flex items-center gap-2 sm:gap-3">
            <button
              type="button"
              role="switch"
              aria-checked={isWebPaused}
              disabled={switchingMode}
              onClick={handleToggleOperationalMode}
              title={
                isWebPaused
                  ? "Clic para reabrir las compras online"
                  : "Clic para pausar compras online mientras atendés en el local"
              }
              className={`flex items-center gap-2 px-3 py-1.5 rounded-full text-xs font-semibold transition-all cursor-pointer border ${
                isWebPaused
                  ? "bg-accent-yellow-100 text-accent-yellow-700 border-accent-yellow-300 hover:bg-accent-yellow-200/80"
                  : "bg-white text-neutral-700 border-white/80 hover:bg-neutral-100"
              } disabled:opacity-70`}
            >
              {switchingMode ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin shrink-0 text-primary-500" />
              ) : (
                <span
                  className={`w-2.5 h-2.5 rounded-full shrink-0 ${
                    isWebPaused ? "bg-accent-yellow-500" : "bg-accent-green-500"
                  }`}
                />
              )}
              <span className="hidden md:inline">
                {isWebPaused
                  ? "Local Físico Abierto - Web Pausada"
                  : "Tienda Online Abierta"}
              </span>
              <span className="md:hidden">
                {isWebPaused ? "Web Pausada" : "Web Abierta"}
              </span>
              <span
                className={`relative inline-flex h-4 w-7 items-center rounded-full transition-colors ml-0.5 ${
                  isWebPaused ? "bg-accent-yellow-500" : "bg-accent-green-500"
                }`}
              >
                <span
                  className={`inline-block h-3 w-3 transform rounded-full bg-white transition-transform ${
                    isWebPaused ? "translate-x-3.5" : "translate-x-0.5"
                  }`}
                />
              </span>
            </button>

            <a
              href="/"
              target="_blank"
              rel="noopener noreferrer"
              className="hidden sm:inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-white/90 hover:text-white hover:bg-primary-500/80 transition-colors"
              title="Abrir tienda pública en una nueva pestaña"
            >
              <ExternalLink className="w-3.5 h-3.5" />
              <span className="hidden xl:inline">Ver tienda</span>
            </a>

            <div
              className="hidden lg:flex items-center gap-2 px-3 py-1.5 rounded-full bg-primary-500/70 border border-white/15 text-xs font-medium max-w-[210px]"
              title={user?.email || ""}
            >
              <UserIcon className="w-3.5 h-3.5 shrink-0 text-primary-100" />
              <span className="truncate">{user?.email || "Administrador"}</span>
            </div>

            <button
              type="button"
              onClick={handleLogout}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-white/15 hover:bg-white/25 active:bg-primary-600 text-xs font-semibold transition-colors cursor-pointer"
              title="Cerrar sesión"
            >
              <LogOut className="w-4 h-4" />
              <span className="hidden sm:inline">Cerrar sesión</span>
            </button>
          </div>
        </div>
      </header>

      {modeError && (
        <div
          role="alert"
          className="bg-accent-red-100 border-b border-accent-red-200 text-accent-red-600 px-4 py-2 text-xs sm:text-sm flex items-center justify-between gap-2"
        >
          <div className="flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{modeError}</span>
          </div>
          <button
            type="button"
            onClick={() => setModeError("")}
            className="p-1 hover:bg-accent-red-200/50 rounded-lg cursor-pointer"
            aria-label="Cerrar alerta"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      <div className="flex flex-1 min-h-0 relative">
        {/* Mobile sidebar backdrop */}
        {mobileMenuOpen && (
          <div
            className="fixed inset-0 z-30 bg-neutral-700/40 lg:hidden"
            onClick={() => setMobileMenuOpen(false)}
          />
        )}

        {/* Sidebar */}
        <aside
          className={`fixed lg:static inset-y-0 left-0 z-40 bg-white border-r border-neutral-100 flex flex-col transition-all duration-200 ${
            mobileMenuOpen ? "translate-x-0 w-64" : "-translate-x-full lg:translate-x-0"
          } ${sidebarOpenDesktop ? "lg:w-64" : "lg:w-0 lg:overflow-hidden lg:border-r-0"}`}
        >
          <div className="flex items-center justify-between px-4 h-14 border-b border-neutral-100 lg:hidden">
            <span className="font-heading text-sm font-bold text-neutral-700">
              Navegación Admin
            </span>
            <button
              type="button"
              onClick={() => setMobileMenuOpen(false)}
              className="p-1.5 rounded-lg text-neutral-400 hover:bg-neutral-100 cursor-pointer"
              aria-label="Cerrar menú"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          <nav className="flex-1 py-4 px-3 space-y-1 overflow-y-auto">
            {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
              <NavLink
                key={to}
                to={to}
                end={end}
                onClick={() => setMobileMenuOpen(false)}
                className={({ isActive }) =>
                  `flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-sm transition-all ${
                    isActive
                      ? "bg-primary-100/60 text-primary-500 font-semibold shadow-2xs"
                      : "text-neutral-500 hover:bg-neutral-100/70 hover:text-neutral-700 font-medium"
                  }`
                }
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span className="truncate">{label}</span>
              </NavLink>
            ))}
          </nav>

          <div className="p-4 border-t border-neutral-100 text-xs text-neutral-300">
            <p className="font-semibold text-neutral-500 truncate">
              {user?.storeName || "Las Mili y Una"}
            </p>
            <p className="truncate mt-0.5">{user?.email}</p>
          </div>
        </aside>

        {/* Main content */}
        <main className="flex-1 min-w-0 p-4 sm:p-6 lg:p-8 overflow-x-hidden">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
