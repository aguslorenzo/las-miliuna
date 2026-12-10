import { Outlet } from "react-router-dom";
import { StoreStatusBanner } from "./StoreStatusBanner";
import { CartDrawer } from "./CartDrawer";
import { CheckoutModal } from "./CheckoutModal";

export function PublicLayout() {
  return (
    <>
      <StoreStatusBanner />
      <Outlet />
      <CartDrawer />
      <CheckoutModal />
    </>
  );
}
