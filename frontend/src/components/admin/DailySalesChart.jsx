import { useMemo, useState } from "react";
import { BarChart3 } from "lucide-react";
import { formatArs } from "../../utils/formatters";
import { formatDisplayDateAr, formatShortDateAr } from "../../utils/dateAr";

const CHART_WIDTH = 760;
const CHART_HEIGHT = 250;
const PADDING = { top: 20, right: 16, bottom: 36, left: 72 };
const PLOT_WIDTH = CHART_WIDTH - PADDING.left - PADDING.right;
const PLOT_HEIGHT = CHART_HEIGHT - PADDING.top - PADDING.bottom;

export function DailySalesChart({ series = [], loading = false }) {
  const [activeIndex, setActiveIndex] = useState(null);

  const normalizedSeries = useMemo(
    () =>
      Array.isArray(series)
        ? series.map((point) => ({
            date: point?.date || "",
            orderCount: Number(point?.orderCount) || 0,
            grossRevenue: Math.max(0, Number(point?.grossRevenue) || 0),
          }))
        : [],
    [series]
  );

  const maxRevenue = useMemo(
    () =>
      normalizedSeries.reduce(
        (acc, point) => (point.grossRevenue > acc ? point.grossRevenue : acc),
        0
      ),
    [normalizedSeries]
  );

  // Guard against division by zero when maxRevenue === 0
  const safeMax = Math.max(maxRevenue, 1);
  const hasSales = maxRevenue > 0;

  const yTicks = useMemo(() => {
    const steps = [0, 0.33, 0.66, 1];
    return steps.map((ratio) => ({
      ratio,
      value: hasSales ? Math.round(maxRevenue * ratio) : 0,
      y: PADDING.top + PLOT_HEIGHT - ratio * PLOT_HEIGHT,
    }));
  }, [hasSales, maxRevenue]);

  const count = normalizedSeries.length;
  const stepWidth = count > 0 ? PLOT_WIDTH / count : PLOT_WIDTH;
  const barWidth = Math.max(6, Math.min(34, stepWidth * 0.64));
  const labelInterval = count > 10 ? Math.ceil(count / 8) : 1;

  const activePoint =
    activeIndex !== null && activeIndex >= 0 && activeIndex < count
      ? normalizedSeries[activeIndex]
      : null;

  return (
    <section className="bg-white rounded-2xl border border-neutral-100 shadow-xs p-5 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
        <div>
          <h2 className="font-heading text-lg font-bold text-neutral-700 flex items-center gap-2">
            <BarChart3 className="w-5 h-5 text-primary-400" />
            Evolución diaria de ventas
          </h2>
          <p className="text-xs text-neutral-300 mt-0.5">
            Facturación percibida por día en horario Argentina
          </p>
        </div>

        {activePoint ? (
          <div className="px-3 py-1.5 rounded-xl bg-primary-100/50 border border-primary-200/70 text-xs text-neutral-700 flex items-center gap-3">
            <span className="font-semibold text-primary-600">
              {formatDisplayDateAr(activePoint.date)}
            </span>
            <span className="font-bold text-neutral-700">
              {formatArs(activePoint.grossRevenue)}
            </span>
            <span className="text-neutral-400">
              {activePoint.orderCount}{" "}
              {activePoint.orderCount === 1 ? "orden" : "órdenes"}
            </span>
          </div>
        ) : (
          <span className="text-xs text-neutral-300">
            Pasá el cursor sobre una barra para ver el detalle
          </span>
        )}
      </div>

      {loading ? (
        <div className="h-[250px] rounded-xl bg-neutral-100/60 animate-pulse" />
      ) : count === 0 ? (
        <div className="h-[220px] flex flex-col items-center justify-center rounded-xl border border-dashed border-neutral-200 text-neutral-300 text-sm">
          No hay datos de serie diaria para el rango seleccionado.
        </div>
      ) : (
        <div className="relative">
          {!hasSales && (
            <div className="mb-3 rounded-xl bg-neutral-100/60 border border-neutral-100 px-3.5 py-2 text-xs text-neutral-400">
              Sin ventas cobradas en el rango de fechas seleccionado.
            </div>
          )}

          <div className="w-full overflow-x-auto">
            <svg
              viewBox={`0 0 ${CHART_WIDTH} ${CHART_HEIGHT}`}
              className="w-full min-w-[460px] h-auto select-none"
              role="img"
              aria-label="Gráfico de evolución diaria de ventas en pesos argentinos"
              onMouseLeave={() => setActiveIndex(null)}
            >
              {/* Horizontal grid lines & Y-axis labels */}
              {yTicks.map((tick, idx) => (
                <g key={idx}>
                  <line
                    x1={PADDING.left}
                    y1={tick.y}
                    x2={CHART_WIDTH - PADDING.right}
                    y2={tick.y}
                    stroke="#E2E8F0"
                    strokeDasharray={idx === 0 ? undefined : "3 3"}
                    strokeWidth="1"
                  />
                  <text
                    x={PADDING.left - 10}
                    y={tick.y + 4}
                    textAnchor="end"
                    className="fill-neutral-400 text-[10px] font-sans"
                  >
                    {idx === 0 && !hasSales
                      ? "$0"
                      : idx > 0 && !hasSales
                        ? ""
                        : formatArs(tick.value)}
                  </text>
                </g>
              ))}

              {/* Bars */}
              {normalizedSeries.map((point, index) => {
                const ratio = hasSales ? point.grossRevenue / safeMax : 0;
                const rawHeight = ratio * PLOT_HEIGHT;
                const barHeight =
                  point.grossRevenue > 0 ? Math.max(4, rawHeight) : 2;
                const centerX = PADDING.left + index * stepWidth + stepWidth / 2;
                const x = centerX - barWidth / 2;
                const y = PADDING.top + PLOT_HEIGHT - barHeight;
                const isActive = activeIndex === index;
                const showLabel =
                  index === 0 ||
                  index === count - 1 ||
                  index % labelInterval === 0;

                return (
                  <g
                    key={point.date || index}
                    tabIndex={0}
                    role="button"
                    aria-label={`${formatDisplayDateAr(point.date)}: ${formatArs(point.grossRevenue)}, ${point.orderCount} órdenes`}
                    className="cursor-pointer outline-none"
                    onMouseEnter={() => setActiveIndex(index)}
                    onFocus={() => setActiveIndex(index)}
                    onBlur={() => setActiveIndex(null)}
                  >
                    {/* Invisible hover hit column */}
                    <rect
                      x={PADDING.left + index * stepWidth}
                      y={PADDING.top}
                      width={Math.max(stepWidth, 1)}
                      height={PLOT_HEIGHT}
                      fill={isActive ? "#FDD8E3" : "transparent"}
                      fillOpacity={isActive ? 0.28 : 0}
                      rx="4"
                    />

                    {/* Actual bar */}
                    <rect
                      x={x}
                      y={y}
                      width={barWidth}
                      height={barHeight}
                      rx="4"
                      fill={
                        point.grossRevenue === 0
                          ? "#E2E8F0"
                          : isActive
                            ? "#D50547"
                            : "#E60049"
                      }
                      className="transition-colors duration-150"
                    />

                    {/* X-axis label */}
                    {showLabel && (
                      <text
                        x={centerX}
                        y={CHART_HEIGHT - 12}
                        textAnchor="middle"
                        className={`text-[10px] font-sans ${
                          isActive
                            ? "fill-primary-500 font-bold"
                            : "fill-neutral-400"
                        }`}
                      >
                        {formatShortDateAr(point.date)}
                      </text>
                    )}
                  </g>
                );
              })}
            </svg>
          </div>
        </div>
      )}
    </section>
  );
}
