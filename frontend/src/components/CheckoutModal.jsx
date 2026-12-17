import { useEffect, useState } from "react";
import {
  X,
  Check,
  Plus,
  Minus,
  AlertCircle,
  CreditCard,
  ImageOff,
  Loader2,
  Store,
  Truck,
} from "lucide-react";
import { useCart } from "../context/CartContext";
import { useStoreStatus } from "../context/StoreStatusContext";
import { createCheckout, estimateShipping } from "../api/publicApi";
import { formatArs } from "../utils/formatters";

const INITIAL_FORM = {
  nombre: "",
  apellido: "",
  email: "",
  telefono: "",
  isPickup: false,
  direccion: "",
  provincia: "",
  localidad: "",
  codigoPostal: "",
  departamento: "",
  notas: "",
};

export function CheckoutModal() {
  const {
    isCheckoutOpen,
    closeCheckout,
    cartItems,
    subtotal,
    pendingOrder,
    setPendingOrder,
    clearPendingOrder,
    updateQuantity,
    triggerCatalogRefresh,
  } = useCart();
  const { isWebPaused, refreshStatus } = useStoreStatus();

  const [step, setStep] = useState(1);
  const [formData, setFormData] = useState(INITIAL_FORM);
  const [shippingEstimate, setShippingEstimate] = useState(null);
  const [shippingLoading, setShippingLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState(null);

  // Reset transient state when modal opens/closes
  useEffect(() => {
    if (!isCheckoutOpen) {
      setStep(1);
      setSubmitError(null);
      setSubmitting(false);
    }
  }, [isCheckoutOpen]);

  // Debounced shipping estimate lookup when SHIPPING + zipCode present
  useEffect(() => {
    if (!isCheckoutOpen || formData.isPickup) {
      setShippingEstimate(null);
      setShippingLoading(false);
      return;
    }

    const zip = formData.codigoPostal.trim();
    if (zip.length < 3) {
      setShippingEstimate(null);
      setShippingLoading(false);
      return;
    }

    const controller = new AbortController();
    const timer = setTimeout(() => {
      setShippingLoading(true);
      estimateShipping(zip, controller.signal)
        .then((res) => {
          setShippingEstimate(res);
        })
        .catch((err) => {
          if (err.name !== "AbortError") {
            setShippingEstimate(null);
          }
        })
        .finally(() => {
          if (!controller.signal.aborted) {
            setShippingLoading(false);
          }
        });
    }, 350);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [isCheckoutOpen, formData.isPickup, formData.codigoPostal]);

  if (!isCheckoutOpen) return null;

  const handleChange = (e) => {
    const { name, value, type, checked } = e.target;
    setSubmitError(null);
    setFormData((prev) => ({
      ...prev,
      [name]: type === "checkbox" ? checked : value,
    }));
  };

  const handleNext = (e) => {
    e.preventDefault();
    setSubmitError(null);
    if (step < 3) setStep(step + 1);
  };

  const handleConfirmCheckout = async () => {
    if (submitting || cartItems.length === 0 || isWebPaused) return;
    setSubmitting(true);
    setSubmitError(null);

    const customerName = `${formData.nombre.trim()} ${formData.apellido.trim()}`.trim();
    const fulfillmentType = formData.isPickup ? "STORE_PICKUP" : "SHIPPING";

    const payload = {
      items: cartItems.map((item) => ({
        productId: item.id,
        quantity: item.quantity,
      })),
      fulfillmentType,
      customerName,
      customerPhone: formData.telefono.trim(),
      customerEmail: formData.email.trim() || null,
      shippingAddress: formData.isPickup
        ? null
        : {
            street: formData.direccion.trim(),
            city: formData.localidad.trim(),
            province: formData.provincia.trim(),
            zipCode: formData.codigoPostal.trim(),
            notes: formData.departamento.trim() || null,
          },
      notes: formData.notas.trim() || null,
    };

    try {
      const response = await createCheckout(payload);
      if (response?.checkoutUrl) {
        setPendingOrder({
          orderNumber: response.orderNumber,
          publicAccessToken: response.publicAccessToken,
          checkoutUrl: response.checkoutUrl,
          reservationExpiresAt: response.reservationExpiresAt,
        });
        closeCheckout();
        window.location.assign(response.checkoutUrl);
      }
    } catch (err) {
      if (err.status === 423) {
        refreshStatus();
        setSubmitError({
          type: "paused",
          title: "Compras online pausadas",
          detail:
            err.detail ||
            "El local físico está abierto y las compras online están pausadas temporalmente.",
        });
      } else if (err.status === 409) {
        triggerCatalogRefresh();
        setSubmitError({
          type: "conflict",
          title: "Stock actualizado",
          detail:
            err.detail ||
            "Alguien compró las últimas unidades disponibles. Revisá las cantidades en tu carrito e intentá nuevamente.",
        });
      } else {
        const fieldMessages = err.errors
          ? Object.values(err.errors).join(" ")
          : "";
        setSubmitError({
          type: "error",
          title: err.title || "No pudimos procesar tu pedido",
          detail: fieldMessages
            ? `${err.detail} ${fieldMessages}`
            : err.detail || "Ocurrió un error al iniciar el pago. Intentá nuevamente.",
        });
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 sm:p-6 font-sans">
      {/* overlay */}
      <div
        onClick={closeCheckout}
        className="fixed inset-0 bg-neutral-600/40 backdrop-blur-xs transition-opacity"
      />

      {/* modal */}
      <div className="relative w-full max-w-4xl bg-white rounded-3xl shadow-2xl overflow-hidden z-10 max-h-[90vh] flex flex-col border border-neutral-100">
        <button
          type="button"
          onClick={closeCheckout}
          className="absolute top-5 right-5 p-2 text-neutral-300 hover:text-neutral-600 rounded-full hover:bg-neutral-100 transition-colors z-20 cursor-pointer"
          aria-label="Cerrar checkout"
        >
          <X className="w-5 h-5" />
        </button>

        {/* Stepper */}
        <div className="px-8 pt-8 pb-4 border-b border-neutral-100">
          <div className="flex items-center justify-center gap-2 sm:gap-6 max-w-lg mx-auto">
            <div className="flex items-center gap-2">
              <span
                className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-bold transition-colors ${
                  step >= 1
                    ? "bg-neutral-600 text-white"
                    : "bg-neutral-100 text-neutral-400"
                }`}
              >
                1
              </span>
              <span
                className={`text-xs font-bold hidden sm:inline ${
                  step >= 1 ? "text-neutral-600" : "text-neutral-300"
                }`}
              >
                Datos y entrega
              </span>
            </div>

            <div
              className={`h-0.5 w-8 sm:w-12 ${
                step >= 2 ? "bg-neutral-600" : "bg-neutral-100"
              }`}
            />

            <div className="flex items-center gap-2">
              <span
                className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-bold transition-colors ${
                  step >= 2
                    ? "bg-neutral-600 text-white"
                    : "bg-neutral-100 text-neutral-400"
                }`}
              >
                2
              </span>
              <span
                className={`text-xs font-bold hidden sm:inline ${
                  step >= 2 ? "text-neutral-600" : "text-neutral-300"
                }`}
              >
                Medio de pago
              </span>
            </div>

            <div
              className={`h-0.5 w-8 sm:w-12 ${
                step >= 3 ? "bg-neutral-600" : "bg-neutral-100"
              }`}
            />

            <div className="flex items-center gap-2">
              <span
                className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-bold transition-colors ${
                  step === 3
                    ? "bg-primary-400 text-white"
                    : "bg-neutral-100 text-neutral-400"
                }`}
              >
                3
              </span>
              <span
                className={`text-xs font-bold hidden sm:inline ${
                  step === 3 ? "text-primary-400" : "text-neutral-300"
                }`}
              >
                Confirmar
              </span>
            </div>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 flex-1 overflow-y-auto">
          <div className="lg:col-span-7 p-6 sm:p-8 space-y-5">
            {pendingOrder && (
              <div className="p-3.5 rounded-2xl bg-primary-50/70 border border-primary-200 text-xs space-y-2">
                <div className="flex items-start justify-between gap-2">
                  <p className="font-bold text-primary-700">
                    Ya tenés una reserva activa (#{pendingOrder.orderNumber})
                  </p>
                  <button
                    type="button"
                    onClick={clearPendingOrder}
                    className="text-[11px] text-neutral-400 hover:text-neutral-700 cursor-pointer"
                  >
                    Descartar
                  </button>
                </div>
                <p className="text-[11px] text-neutral-600 leading-relaxed">
                  Si volviste atrás desde Mercado Pago, podés retomar ese mismo pago
                  sin crear una nueva orden ni chocar con tu propia reserva.
                </p>
                <a
                  href={pendingOrder.checkoutUrl}
                  className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-primary-500 hover:bg-primary-600 text-white font-bold text-[11px] transition-colors"
                >
                  <CreditCard className="w-3.5 h-3.5" />
                  Retomar pago en Mercado Pago
                </a>
              </div>
            )}

            {isWebPaused && (
              <div className="flex items-start gap-2.5 p-3.5 rounded-2xl bg-amber-50 border border-amber-200 text-amber-900 text-xs">
                <Store className="w-4 h-4 shrink-0 mt-0.5 text-amber-600" />
                <div>
                  <p className="font-bold">Local físico abierto</p>
                  <p className="mt-0.5 text-amber-800">
                    Las compras online están pausadas temporalmente mientras
                    atendemos en el local.
                  </p>
                </div>
              </div>
            )}

            {submitError && (
              <div
                role="alert"
                className={`flex items-start gap-2.5 p-3.5 rounded-2xl border text-xs ${
                  submitError.type === "paused"
                    ? "bg-amber-50 border-amber-200 text-amber-900"
                    : "bg-red-50 border-red-200 text-red-800"
                }`}
              >
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <div>
                  <p className="font-bold">{submitError.title}</p>
                  <p className="mt-0.5">{submitError.detail}</p>
                </div>
              </div>
            )}

            {step === 1 && (
              <form onSubmit={handleNext} className="space-y-4">
                <div className="grid grid-cols-2 gap-3">
                  <input
                    type="text"
                    name="nombre"
                    placeholder="Nombre *"
                    required
                    value={formData.nombre}
                    onChange={handleChange}
                    className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                  />
                  <input
                    type="text"
                    name="apellido"
                    placeholder="Apellido *"
                    required
                    value={formData.apellido}
                    onChange={handleChange}
                    className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                  />
                </div>

                <input
                  type="email"
                  name="email"
                  placeholder="Email *"
                  required
                  value={formData.email}
                  onChange={handleChange}
                  className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                />

                <input
                  type="tel"
                  name="telefono"
                  placeholder="Teléfono / WhatsApp *"
                  required
                  value={formData.telefono}
                  onChange={handleChange}
                  className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                />

                <div className="pt-2">
                  <h4 className="text-xs font-bold text-neutral-600 mb-2">
                    Modalidad de entrega
                  </h4>

                  <label className="flex items-center gap-2 cursor-pointer mb-3 select-none">
                    <input
                      type="checkbox"
                      name="isPickup"
                      checked={formData.isPickup}
                      onChange={handleChange}
                      className="w-4 h-4 rounded accent-primary-400 cursor-pointer"
                    />
                    <span className="text-xs text-neutral-500 font-medium">
                      Retiro en Las Miliuna (Sin costo){" "}
                      <a
                        href="https://maps.app.goo.gl/oGJHNh2MTEwvK1Uw7"
                        target="_blank"
                        rel="noopener noreferrer"
                        className="text-primary-400 font-bold underline"
                      >
                        (ver ubicación)
                      </a>
                    </span>
                  </label>

                  {!formData.isPickup && (
                    <div className="space-y-3">
                      <input
                        type="text"
                        name="direccion"
                        placeholder="Calle y número *"
                        required={!formData.isPickup}
                        value={formData.direccion}
                        onChange={handleChange}
                        className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                      />

                      <div className="grid grid-cols-2 gap-3">
                        <input
                          type="text"
                          name="provincia"
                          placeholder="Provincia *"
                          required={!formData.isPickup}
                          value={formData.provincia}
                          onChange={handleChange}
                          className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                        />
                        <input
                          type="text"
                          name="localidad"
                          placeholder="Localidad *"
                          required={!formData.isPickup}
                          value={formData.localidad}
                          onChange={handleChange}
                          className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                        />
                      </div>

                      <div className="grid grid-cols-2 gap-3">
                        <input
                          type="text"
                          name="codigoPostal"
                          placeholder="Código postal (ej. 7000) *"
                          required={!formData.isPickup}
                          value={formData.codigoPostal}
                          onChange={handleChange}
                          className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                        />
                        <input
                          type="text"
                          name="departamento"
                          placeholder="Piso / Depto / Referencias (opc)"
                          value={formData.departamento}
                          onChange={handleChange}
                          className="w-full px-3.5 py-2.5 text-xs rounded-xl border border-neutral-200/80 focus:border-primary-400 focus:outline-none"
                        />
                      </div>

                      {/* Estimación informativa de envío */}
                      {shippingLoading && (
                        <div className="flex items-center gap-2 text-[11px] text-neutral-400 px-1">
                          <Loader2 className="w-3.5 h-3.5 animate-spin" />
                          Calculando envío estimado...
                        </div>
                      )}

                      {!shippingLoading && shippingEstimate && (
                        <div className="p-3 rounded-xl bg-secondary-purple-100/50 border border-neutral-200/70 text-[11px] text-neutral-600 space-y-1">
                          <div className="flex items-start gap-1.5 font-bold text-neutral-700">
                            <Truck className="w-3.5 h-3.5 text-primary-500 shrink-0 mt-0.5" />
                            <span>
                              {shippingEstimate.matched &&
                              shippingEstimate.estimatedPrice != null ? (
                                <>
                                  Estimado para{" "}
                                  <span className="text-neutral-800">
                                    {shippingEstimate.zoneName} (CP{" "}
                                    {formData.codigoPostal.trim()})
                                  </span>
                                  :{" "}
                                  <span className="text-primary-600">
                                    {formatArs(shippingEstimate.estimatedPrice)}
                                  </span>{" "}
                                  — se coordina aparte con Mili
                                </>
                              ) : (
                                <>
                                  Sin tarifa fija para CP{" "}
                                  {formData.codigoPostal.trim()} — envío a
                                  coordinar aparte con Mili
                                </>
                              )}
                            </span>
                          </div>
                          <p className="text-neutral-500 leading-relaxed">
                            Dato informativo: el envío se coordina y abona aparte
                            con Mili por WhatsApp. MercadoPago cobra únicamente
                            el subtotal de los productos.
                          </p>
                        </div>
                      )}
                    </div>
                  )}
                </div>

                <button
                  type="submit"
                  className="font-heading w-full py-3 bg-neutral-600 hover:bg-neutral-700 text-white font-semibold text-xs rounded-xl transition-all cursor-pointer mt-4"
                >
                  Continuar
                </button>
              </form>
            )}

            {step === 2 && (
              <div className="space-y-4">
                <h3 className="font-heading font-bold text-sm text-neutral-600">
                  Medio de pago online
                </h3>

                <div className="p-4 border-2 border-primary-300 bg-primary-50/30 rounded-2xl space-y-2">
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-xl bg-primary-100 text-primary-600 flex items-center justify-center shrink-0">
                      <CreditCard className="w-5 h-5" />
                    </div>
                    <div>
                      <p className="text-xs font-bold text-neutral-700">
                        MercadoPago
                      </p>
                      <p className="text-[11px] text-neutral-500">
                        Tarjetas de crédito, débito o dinero en cuenta de
                        MercadoPago.
                      </p>
                    </div>
                  </div>
                  <p className="text-[11px] text-neutral-500 leading-relaxed pt-1 border-t border-primary-100">
                    Al confirmar, reservamos tu stock por 15 minutos y te
                    redirigimos de forma segura para completar el pago de{" "}
                    <strong className="text-neutral-700">
                      {formatArs(subtotal)}
                    </strong>{" "}
                    (solo productos).
                    {!formData.isPickup &&
                      " El envío se coordina y abona aparte con Mili por WhatsApp."}
                  </p>
                </div>

                <div className="flex gap-3 pt-4">
                  <button
                    type="button"
                    onClick={() => setStep(1)}
                    className="py-3 px-4 bg-neutral-100 text-neutral-500 font-semibold text-xs rounded-xl hover:bg-neutral-200 cursor-pointer"
                  >
                    Volver
                  </button>
                  <button
                    type="button"
                    onClick={() => setStep(3)}
                    className="font-heading flex-1 py-3 bg-neutral-600 hover:bg-neutral-700 text-white font-semibold text-xs rounded-xl cursor-pointer"
                  >
                    Continuar
                  </button>
                </div>
              </div>
            )}

            {step === 3 && (
              <div className="space-y-4 text-center py-4">
                <div className="w-12 h-12 bg-primary-100 text-primary-500 rounded-full flex items-center justify-center mx-auto">
                  <Check className="w-6 h-6" />
                </div>
                <h3 className="font-heading text-lg font-bold text-neutral-600">
                  ¡Todo listo para pagar!
                </h3>
                <p className="text-xs text-neutral-500 max-w-sm mx-auto leading-relaxed">
                  Al confirmar, reservaremos tus productos y te llevaremos a
                  MercadoPago para abonar{" "}
                  <strong className="text-neutral-700">
                    {formatArs(subtotal)}
                  </strong>
                  . Luego volverás acá con tu resumen y acceso directo al
                  WhatsApp de Las Miliuna.
                </p>

                <div className="text-left bg-neutral-50 rounded-2xl p-3.5 text-[11px] text-neutral-500 space-y-1 max-w-sm mx-auto border border-neutral-100">
                  <p>
                    <strong className="text-neutral-700">Comprador:</strong>{" "}
                    {formData.nombre} {formData.apellido} ({formData.telefono})
                  </p>
                  <p>
                    <strong className="text-neutral-700">Entrega:</strong>{" "}
                    {formData.isPickup
                      ? "Retiro en el local físico"
                      : `${formData.direccion}, ${formData.localidad} (CP ${formData.codigoPostal})`}
                  </p>
                </div>

                <div className="flex gap-3 pt-4">
                  <button
                    type="button"
                    disabled={submitting}
                    onClick={() => setStep(2)}
                    className="py-3 px-4 bg-neutral-100 text-neutral-500 font-semibold text-xs rounded-xl hover:bg-neutral-200 disabled:opacity-50 cursor-pointer"
                  >
                    Volver
                  </button>
                  <button
                    type="button"
                    disabled={
                      submitting || cartItems.length === 0 || isWebPaused
                    }
                    onClick={handleConfirmCheckout}
                    className="font-heading flex-1 py-3 bg-primary-400 hover:bg-primary-500 disabled:bg-neutral-200 disabled:text-neutral-400 disabled:cursor-not-allowed text-white font-bold text-xs rounded-xl shadow-md inline-flex items-center justify-center gap-2 cursor-pointer"
                  >
                    {submitting && (
                      <Loader2 className="w-4 h-4 animate-spin" />
                    )}
                    {isWebPaused
                      ? "Compras online pausadas"
                      : submitting
                        ? "Generando pago..."
                        : "Confirmar y pagar con MercadoPago"}
                  </button>
                </div>
              </div>
            )}
          </div>

          {/* Resumen lateral */}
          <div className="lg:col-span-5 bg-neutral-100/30 p-6 sm:p-8 border-t lg:border-t-0 lg:border-l border-neutral-100 flex flex-col justify-between">
            <div>
              <div className="flex items-center justify-between mb-4">
                <h3 className="font-heading font-bold text-sm text-neutral-600">
                  Tu Carrito
                </h3>
                <span className="text-[11px] text-neutral-400 font-medium">
                  {cartItems.length}{" "}
                  {cartItems.length === 1 ? "producto" : "productos"}
                </span>
              </div>

              <div className="space-y-3 max-h-60 overflow-y-auto pr-1">
                {cartItems.map((item) => {
                  const atMaxStock =
                    typeof item.stockAvailable === "number" &&
                    item.quantity >= item.stockAvailable;
                  return (
                    <div
                      key={item.id}
                      className="flex items-center gap-3 bg-white p-2.5 rounded-xl border border-neutral-100 shadow-2xs"
                    >
                      {item.imageUrl ? (
                        <img
                          src={item.imageUrl}
                          alt={item.name}
                          className="w-12 h-12 object-cover rounded-lg bg-neutral-100 shrink-0"
                        />
                      ) : (
                        <div className="w-12 h-12 rounded-lg bg-neutral-100 flex items-center justify-center text-neutral-300 shrink-0">
                          <ImageOff className="w-4 h-4" />
                        </div>
                      )}
                      <div className="flex-1 min-w-0">
                        <h4 className="font-bold text-xs text-neutral-600 truncate">
                          {item.name}
                        </h4>
                        <p className="text-[10px] text-neutral-400 truncate">
                          {item.merchantBrandName}
                        </p>

                        <div className="flex items-center gap-1 mt-1">
                          <button
                            type="button"
                            onClick={() => updateQuantity(item.id, -1)}
                            className="p-0.5 text-neutral-400 hover:text-neutral-700 cursor-pointer"
                            aria-label="Restar"
                          >
                            <Minus className="w-3 h-3" />
                          </button>
                          <span className="text-xs font-semibold px-1 text-neutral-600">
                            {item.quantity}
                          </span>
                          <button
                            type="button"
                            disabled={atMaxStock}
                            onClick={() => updateQuantity(item.id, 1)}
                            className="p-0.5 text-neutral-400 hover:text-neutral-700 disabled:opacity-35 cursor-pointer"
                            aria-label="Sumar"
                          >
                            <Plus className="w-3 h-3" />
                          </button>
                        </div>
                      </div>
                      <div className="text-right">
                        <span className="text-xs font-bold text-neutral-600">
                          {formatArs(item.unitPrice * item.quantity)}
                        </span>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>

            <div className="pt-4 border-t border-neutral-200/60 mt-4 space-y-2">
              <div className="flex justify-between text-xs text-neutral-500">
                <span>Subtotal productos</span>
                <span>{formatArs(subtotal)}</span>
              </div>

              <div className="flex justify-between items-start text-xs text-neutral-400 gap-2">
                <span>
                  Envío estimado{" "}
                  <span className="block text-[10px]">
                    (informativo, se abona aparte)
                  </span>
                </span>
                <span className="text-right font-medium text-neutral-500">
                  {formData.isPickup
                    ? "Retiro en local ($0)"
                    : shippingEstimate?.matched &&
                        shippingEstimate.estimatedPrice != null
                      ? `${formatArs(shippingEstimate.estimatedPrice)} (${shippingEstimate.zoneName}, CP ${formData.codigoPostal.trim()})`
                      : "A coordinar"}
                </span>
              </div>

              <div className="flex justify-between text-sm font-bold text-neutral-600 pt-2 border-t border-neutral-200/60">
                <span>Total a pagar (MercadoPago)</span>
                <span className="font-heading text-primary-500 text-base">
                  {formatArs(subtotal)}
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
