import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Sparkles, RotateCw, MapPin } from "lucide-react";
import { Footer } from "../components/Footer";
import { Navbar } from "../components/Navbar";
import { TopBanner } from "../components/TopBanner";
import { getPublicMerchants } from "../api/publicApi";

const CARD_LAYOUTS = [
  "col-span-1 h-[190px] md:translate-y-6",
  "col-span-1 h-[250px] md:-translate-y-3",
  "col-span-1 h-[160px] md:translate-y-10",
  "col-span-1 h-[220px] md:-translate-y-6",
  "col-span-1 h-[180px] md:translate-y-2",
  "col-span-1 h-[230px] md:-translate-y-8",
];

const FALLBACK_GRADIENTS = [
  "from-primary-300 via-primary-400 to-secondary-purple-400",
  "from-secondary-purple-300 via-primary-300 to-primary-500",
  "from-neutral-500 via-primary-400 to-primary-600",
];

export function Entrepreneurs() {
  const [merchants, setMerchants] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [flippedCards, setFlippedCards] = useState({});
  const [failedImages, setFailedImages] = useState({});

  useEffect(() => {
    const controller = new AbortController();
    getPublicMerchants(controller.signal)
      .then((data) => {
        setMerchants(Array.isArray(data) ? data : []);
        setError(null);
      })
      .catch((err) => {
        if (err.name !== "AbortError") {
          setError(err.detail || "No pudimos cargar los emprendedores.");
        }
      })
      .finally(() => setLoading(false));

    return () => controller.abort();
  }, []);

  const handleCardClick = (id) => {
    setFlippedCards((prev) => ({
      ...prev,
      [id]: !prev[id],
    }));
  };

  return (
    <div className="min-h-screen bg-neutral-50/50 font-sans text-neutral-600 flex flex-col justify-between">
      <TopBanner />
      <Navbar />

      <main className="bg-secondary-purple-100 flex-1 w-full max-w-6xl mx-auto px-4 sm:px-6 py-12">
        {/* Cabecera */}
        <div className="text-center max-w-xl mx-auto space-y-2 mb-20">
          <div className="inline-flex items-center gap-1.5 px-3 py-1 bg-primary-100 text-primary-600 rounded-full text-xs font-bold">
            <Sparkles className="w-3.5 h-3.5" />
            Comunidad Creativa
          </div>
          <h1 className="font-heading text-2xl sm:text-3xl font-bold text-neutral-700">
            Nuestros Emprendedores
          </h1>
          <p className="text-xs text-neutral-400">
            Conocé a los creadores detrás de cada pieza. Hacé clic en las
            tarjetas para descubrir su historia.
          </p>
        </div>

        {loading && (
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-8 md:gap-10 pb-24 pt-4">
            {[1, 2, 3, 4, 5, 6].map((n) => (
              <div
                key={n}
                className="h-52 rounded-2xl bg-white/70 animate-pulse"
              />
            ))}
          </div>
        )}

        {!loading && error && (
          <div className="bg-white rounded-2xl p-8 text-center max-w-md mx-auto">
            <p className="text-sm font-semibold text-neutral-700">{error}</p>
          </div>
        )}

        {!loading && !error && merchants.length === 0 && (
          <div className="bg-white rounded-2xl p-8 text-center max-w-md mx-auto">
            <p className="text-sm text-neutral-500">
              Todavía no hay emprendedores publicados en la tienda.
            </p>
          </div>
        )}

        {/* cards emprendedores */}
        {!loading && !error && merchants.length > 0 && (
          <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 gap-8 md:gap-10 pb-24 pt-4">
            {merchants.map((item, idx) => {
              const id = item.merchantId;
              const isFlipped = flippedCards[id];
              const layout = CARD_LAYOUTS[idx % CARD_LAYOUTS.length];
              const gradient =
                FALLBACK_GRADIENTS[idx % FALLBACK_GRADIENTS.length];
              const hasImage =
                Boolean(item.coverImageUrl) && !failedImages[id];

              return (
                <div
                  key={id}
                  onClick={() => handleCardClick(id)}
                  className={`relative cursor-pointer group perspective-1000 w-full transition-all duration-300 ${layout}`}
                >
                  {/* efecto flip */}
                  <div
                    className={`w-full h-full relative rounded-2xl transition-transform duration-700 shadow-sm hover:shadow-2xl transform-3d ${
                      isFlipped ? "transform-[rotateY(180deg)]" : ""
                    }`}
                  >
                    {/* frente-card */}
                    <div
                      className={`absolute inset-0 w-full h-full rounded-2xl overflow-hidden border border-neutral-200/60 bg-white backface-hidden flex flex-col justify-between p-4 sm:p-5 ${
                        isFlipped ? "pointer-events-none" : ""
                      }`}
                    >
                      <div className="absolute inset-0 z-0 bg-neutral-100 overflow-hidden">
                        {hasImage ? (
                          <img
                            src={item.coverImageUrl}
                            alt={item.brandName}
                            onError={() =>
                              setFailedImages((prev) => ({
                                ...prev,
                                [id]: true,
                              }))
                            }
                            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-500 opacity-90 group-hover:opacity-100"
                          />
                        ) : (
                          <div
                            className={`w-full h-full bg-linear-to-br ${gradient}`}
                          />
                        )}
                        <div className="absolute inset-0 bg-linear-to-t from-black/75 via-black/25 to-transparent" />
                      </div>

                      <div className="relative z-10 flex items-center justify-between">
                        <span className="px-2.5 py-0.5 bg-white/80 backdrop-blur-md text-neutral-700 text-[10px] font-bold rounded-full shadow-xs">
                          {item.location || "Emprendedor Local"}
                        </span>
                      </div>

                      <div className="relative z-10 text-white flex items-end justify-between">
                        <h3 className="font-heading text-base sm:text-lg font-bold tracking-tight">
                          {item.brandName}
                        </h3>

                        <span className="text-[10px] font-semibold bg-white/20 backdrop-blur-md text-white px-2.5 py-1 rounded-lg opacity-0 group-hover:opacity-100 transition-all duration-300 translate-y-1 group-hover:translate-y-0">
                          Conoceme ↺
                        </span>
                      </div>
                    </div>

                    {/* dorso-card */}
                    <div
                      className={`absolute inset-0 w-full h-full rounded-2xl overflow-hidden border border-neutral-200/60 bg-white backface-hidden transform-[rotateY(180deg)] flex flex-col justify-between p-5 shadow-md ${
                        isFlipped ? "" : "pointer-events-none"
                      }`}
                    >
                      <div>
                        <div className="flex items-center justify-between mb-1.5">
                          <Link
                            to={`/catalogo?merchantIds=${encodeURIComponent(id)}`}
                            onClick={(e) => e.stopPropagation()}
                            className="text-[10px] font-bold uppercase tracking-wider text-primary-500 bg-primary-100 hover:bg-primary-200/70 px-2.5 py-0.5 rounded-full transition-colors"
                          >
                            Ver productos
                          </Link>
                          <RotateCw className="w-3 h-3 text-neutral-300" />
                        </div>

                        <h3 className="font-heading text-sm font-bold text-neutral-700 mb-1">
                          {item.brandName}
                        </h3>

                        <p className="text-[11px] text-neutral-400 leading-relaxed line-clamp-3">
                          {item.publicBio ||
                            "Creaciones artesanales y de diseño independiente disponibles en Las Miliuna."}
                        </p>
                      </div>

                      <div className="pt-2 border-t border-neutral-100 flex items-center justify-between text-[11px] gap-2">
                        <span className="flex items-center gap-1 text-neutral-400 font-medium truncate">
                          <MapPin className="w-3.5 h-3.5 text-primary-400 shrink-0" />
                          {item.location || "Tandil y zona"}
                        </span>

                        {item.instagramHandle && (
                          <span className="font-bold text-primary-500 truncate">
                            {item.instagramHandle.startsWith("@")
                              ? item.instagramHandle
                              : `@${item.instagramHandle}`}
                          </span>
                        )}
                      </div>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </main>

      <Footer />
    </div>
  );
}
