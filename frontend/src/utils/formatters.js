import {
  Sparkles,
  Shirt,
  Flame,
  Home,
  Flower2,
  Palette,
  Gift,
  ShoppingBag,
} from "lucide-react";

const arsFormatter = new Intl.NumberFormat("es-AR", {
  style: "currency",
  currency: "ARS",
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

export function formatArs(value) {
  const numeric = Number(value);
  if (!Number.isFinite(numeric)) {
    return "$0";
  }
  return arsFormatter.format(numeric);
}

const CATEGORY_ICON_MAP = [
  { keywords: ["ceram", "mosaic"], icon: Sparkles },
  { keywords: ["textil", "indument", "tejido", "ropa", "manta"], icon: Shirt },
  { keywords: ["vela", "aroma", "fraganc"], icon: Flame },
  { keywords: ["deco", "hogar", "casa", "madera"], icon: Home },
  { keywords: ["cosmet", "botan", "jabon", "natural", "bienestar"], icon: Flower2 },
  { keywords: ["arte", "papel", "cuaderno", "ilustr"], icon: Palette },
  { keywords: ["regalo", "accesor", "cuero"], icon: Gift },
];

export function getCategoryIcon(slug = "") {
  const normalized = String(slug || "").toLowerCase();
  for (const entry of CATEGORY_ICON_MAP) {
    if (entry.keywords.some((kw) => normalized.includes(kw))) {
      return entry.icon;
    }
  }
  return ShoppingBag;
}
