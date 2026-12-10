import { Store } from "lucide-react";
import { useStoreStatus } from "../context/StoreStatusContext";

export function StoreStatusBanner() {
  const { isWebPaused, message } = useStoreStatus();

  if (!isWebPaused) {
    return null;
  }

  return (
    <div
      role="status"
      className="sticky top-0 z-40 w-full bg-amber-50/95 backdrop-blur-xs border-b border-amber-200/90 text-amber-900 px-4 py-2.5 text-xs sm:text-sm shadow-2xs"
    >
      <div className="max-w-7xl mx-auto flex items-center justify-center gap-2 text-center">
        <Store className="w-4 h-4 text-amber-600 shrink-0" />
        <p className="font-medium">
          <strong className="font-bold">Modo vidriera — Local físico abierto:</strong>{" "}
          {message ||
            "Podés recorrer todo el catálogo libremente en modo vidriera, pero las compras online están pausadas temporalmente mientras atendemos en el local."}
        </p>
      </div>
    </div>
  );
}
