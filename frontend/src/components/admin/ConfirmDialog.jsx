import { useEffect } from "react";
import { AlertTriangle, CheckCircle2, HelpCircle, Loader2, X } from "lucide-react";

const TONE_STYLES = {
  danger: {
    headerBg: "bg-accent-red-500 text-white",
    closeHover: "hover:bg-accent-red-600",
    iconWrap: "bg-accent-red-100 text-accent-red-600",
    confirmBtn: "bg-accent-red-500 hover:bg-accent-red-600 text-white",
    Icon: AlertTriangle,
  },
  warning: {
    headerBg: "bg-accent-yellow-500 text-neutral-800",
    closeHover: "hover:bg-accent-yellow-600/20",
    iconWrap: "bg-accent-yellow-100 text-accent-yellow-700",
    confirmBtn: "bg-accent-yellow-500 hover:bg-accent-yellow-600 text-neutral-800",
    Icon: AlertTriangle,
  },
  primary: {
    headerBg: "bg-primary-400 text-white",
    closeHover: "hover:bg-primary-500",
    iconWrap: "bg-primary-100 text-primary-500",
    confirmBtn: "bg-primary-400 hover:bg-primary-500 text-white",
    Icon: HelpCircle,
  },
  success: {
    headerBg: "bg-accent-green-600 text-white",
    closeHover: "hover:bg-accent-green-700",
    iconWrap: "bg-accent-green-100 text-accent-green-700",
    confirmBtn: "bg-accent-green-600 hover:bg-accent-green-700 text-white",
    Icon: CheckCircle2,
  },
};

export function ConfirmDialog({
  open,
  title = "Confirmar acción",
  description = "",
  confirmLabel = "Confirmar",
  cancelLabel = "Cancelar",
  tone = "primary",
  loading = false,
  confirmDisabled = false,
  onConfirm,
  onCancel,
  children,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const handleKeyDown = (e) => {
      if (e.key === "Escape" && !loading) {
        onCancel?.();
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [open, loading, onCancel]);

  if (!open) {
    return null;
  }

  const style = TONE_STYLES[tone] || TONE_STYLES.primary;
  const ToneIcon = style.Icon;

  return (
    <div
      className="fixed inset-0 z-[60] flex items-center justify-center p-4 bg-neutral-700/50 backdrop-blur-[1px]"
      onMouseDown={(e) => {
        if (e.target === e.currentTarget && !loading) {
          onCancel?.();
        }
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="confirm-dialog-title"
        className="w-full max-w-md bg-white rounded-2xl shadow-xl border border-neutral-100 overflow-hidden"
      >
        <div className={`px-5 py-3.5 flex items-center justify-between gap-2 ${style.headerBg}`}>
          <div className="flex items-center gap-2 min-w-0">
            <ToneIcon className="w-4 h-4 shrink-0" />
            <h2 id="confirm-dialog-title" className="font-heading text-sm sm:text-base font-bold truncate">
              {title}
            </h2>
          </div>
          <button
            type="button"
            disabled={loading}
            onClick={() => onCancel?.()}
            aria-label="Cerrar diálogo"
            className={`p-1 rounded-lg transition-colors cursor-pointer disabled:opacity-50 ${style.closeHover}`}
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="p-5 space-y-4">
          {description && (
            <div className="flex items-start gap-3">
              <div className={`p-2 rounded-xl shrink-0 ${style.iconWrap}`}>
                <ToneIcon className="w-4 h-4" />
              </div>
              <p className="text-xs sm:text-sm text-neutral-600 leading-relaxed pt-0.5">
                {description}
              </p>
            </div>
          )}

          {children && <div>{children}</div>}

          <div className="flex items-center justify-end gap-2.5 pt-2 border-t border-neutral-100">
            <button
              type="button"
              disabled={loading}
              onClick={() => onCancel?.()}
              className="px-4 py-2 rounded-xl text-xs font-semibold text-neutral-600 bg-neutral-100 hover:bg-neutral-200 disabled:opacity-50 transition-colors cursor-pointer"
            >
              {cancelLabel}
            </button>
            <button
              type="button"
              disabled={loading || confirmDisabled}
              onClick={() => onConfirm?.()}
              className={`inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold disabled:opacity-60 transition-colors cursor-pointer ${style.confirmBtn}`}
            >
              {loading && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
              {confirmLabel}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
