import { useState } from "react";
import { Navigate, useLocation, useNavigate } from "react-router-dom";
import { AlertCircle, Loader2 } from "lucide-react";
import { useAuth } from "../context/AuthContext";

export function Login() {
  const { login, isAuthenticated, isAdmin, isLoading } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const [formData, setFormData] = useState({
    email: "",
    password: "",
  });
  const [submitting, setSubmitting] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");

  if (!isLoading && isAuthenticated && isAdmin) {
    const target = location.state?.from?.pathname || "/admin";
    return <Navigate to={target} replace />;
  }

  const handleChange = (e) => {
    setFormData((prev) => ({
      ...prev,
      [e.target.name]: e.target.value,
    }));
    if (errorMessage) {
      setErrorMessage("");
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrorMessage("");
    setSubmitting(true);

    try {
      const authenticatedUser = await login({
        email: formData.email.trim(),
        password: formData.password,
      });

      if (authenticatedUser?.role !== "ADMIN") {
        setErrorMessage("Tu cuenta no tiene permisos de administrador para acceder al panel.");
        return;
      }

      const target = location.state?.from?.pathname || "/admin";
      navigate(target, { replace: true });
    } catch (err) {
      setErrorMessage(
        err?.detail ||
          err?.message ||
          "No pudimos iniciar sesión. Verificá tu correo y contraseña."
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="w-full min-h-screen grid grid-cols-1 lg:grid-cols-2 bg-white font-sans">
      <div className="hidden lg:block w-full h-screen bg-[#f5f5f5] overflow-hidden border-r border-neutral-100 sticky top-0">
        <img
          src="/assets/background-login.png"
          alt="Las Mili y Una"
          className="w-full h-full object-cover object-center"
        />
      </div>

      {/* Formulario */}
      <div className="flex items-center justify-center p-6 min-h-screen bg-white">
        <div className="w-full max-w-md bg-white p-8 sm:p-10 rounded-2xl shadow-lg shadow-neutral-100 border border-neutral-100/80">
          <div className="flex justify-center mb-6 lg:hidden">
            <img
              src="/assets/las-miliuna.png"
              alt="Las Mili y Una"
              className="h-12 w-auto object-contain bg-primary-400 px-3 py-1.5 rounded-xl"
            />
          </div>

          <h1 className="font-heading text-3xl font-bold text-center text-neutral-700 mb-2">
            Iniciar sesión
          </h1>
          <p className="text-sm text-center text-neutral-300 mb-8">
            Panel de Administración · Las Mili y Una
          </p>

          {errorMessage && (
            <div
              role="alert"
              className="mb-5 flex items-start gap-2.5 rounded-xl border border-accent-red-200 bg-accent-red-100/40 px-4 py-3 text-sm text-accent-red-600"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-accent-red-400" />
              <span>{errorMessage}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-5">
            <div className="space-y-2">
              <label
                htmlFor="email"
                className="block text-sm font-semibold text-neutral-600"
              >
                Correo Electrónico
              </label>
              <input
                type="email"
                id="email"
                name="email"
                autoComplete="email"
                value={formData.email}
                onChange={handleChange}
                placeholder="admin@lasmiliyuna.com"
                required
                disabled={submitting}
                className="w-full px-4 py-3 text-sm rounded-xl bg-white border border-neutral-200 text-neutral-700 placeholder:text-neutral-300 focus:outline-none focus:border-primary-400 focus:ring-1 focus:ring-primary-400 transition-all disabled:opacity-60"
              />
            </div>

            <div className="space-y-2">
              <label
                htmlFor="password"
                className="block text-sm font-semibold text-neutral-600"
              >
                Contraseña
              </label>
              <input
                type="password"
                id="password"
                name="password"
                autoComplete="current-password"
                value={formData.password}
                onChange={handleChange}
                placeholder="••••••••"
                required
                disabled={submitting}
                className="w-full px-4 py-3 text-sm rounded-xl bg-white border border-neutral-200 text-neutral-700 placeholder:text-neutral-300 focus:outline-none focus:border-primary-400 focus:ring-1 focus:ring-primary-400 transition-all disabled:opacity-60"
              />
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="font-heading w-full py-3.5 px-4 bg-primary-400 hover:bg-primary-500 active:bg-primary-600 disabled:opacity-70 text-white font-semibold text-base rounded-xl transition-all cursor-pointer mt-2 shadow-xs flex items-center justify-center gap-2"
            >
              {submitting ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  Ingresando...
                </>
              ) : (
                "Entrar"
              )}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
