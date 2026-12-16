import { BrowserRouter, Routes, Route } from "react-router-dom";
import { Home } from "./pages/Home";
import { Login } from "./pages/Login";
import { Catalog } from "./pages/Catalog";
import { About } from "./pages/About";
import { Entrepreneurs } from "./pages/Entrepreneurs";
import { CheckoutReturn } from "./pages/CheckoutReturn";
import { StoreStatusProvider } from "./context/StoreStatusContext";
import { CartProvider } from "./context/CartContext";
import { AuthProvider } from "./context/AuthContext";
import { PublicLayout } from "./components/PublicLayout";
import { ScrollToTop } from "./components/ScrollToTop";
import { ProtectedAdminRoute } from "./components/admin/ProtectedAdminRoute";
import { AdminLayout } from "./components/admin/AdminLayout";
import { AdminDashboard } from "./pages/admin/AdminDashboard";
import { AdminPos } from "./pages/admin/AdminPos";
import { AdminOrders } from "./pages/admin/AdminOrders";
import { AdminCatalog } from "./pages/admin/AdminCatalog";
import { AdminMerchants } from "./pages/admin/AdminMerchants";
import { AdminLedger } from "./pages/admin/AdminLedger";
import { AdminShippingZones } from "./pages/admin/AdminShippingZones";

function App() {
  return (
    <AuthProvider>
      <StoreStatusProvider>
        <CartProvider>
          <BrowserRouter>
            <ScrollToTop />
            <Routes>
              {/* Rutas públicas con StoreStatusBanner, CartDrawer y CheckoutModal */}
              <Route element={<PublicLayout />}>
                <Route path="/" element={<Home />} />
                <Route path="/catalogo" element={<Catalog />} />
                <Route path="/nosotras" element={<About />} />
                <Route path="/emprendedores" element={<Entrepreneurs />} />
                <Route path="/checkout/return" element={<CheckoutReturn />} />
                <Route path="/checkout/retorno" element={<CheckoutReturn />} />
              </Route>

              {/* Login administrativo aislado */}
              <Route path="/login" element={<Login />} />

              {/* Panel de Administración protegido */}
              <Route element={<ProtectedAdminRoute />}>
                <Route path="/admin" element={<AdminLayout />}>
                  <Route index element={<AdminDashboard />} />
                  <Route path="pos" element={<AdminPos />} />
                  <Route path="ordenes" element={<AdminOrders />} />
                  <Route path="catalogo" element={<AdminCatalog />} />
                  <Route path="emprendedores" element={<AdminMerchants />} />
                  <Route path="cuenta-corriente" element={<AdminLedger />} />
                  <Route path="envios" element={<AdminShippingZones />} />
                </Route>
              </Route>
            </Routes>
          </BrowserRouter>
        </CartProvider>
      </StoreStatusProvider>
    </AuthProvider>
  );
}

export default App;
