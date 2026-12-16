import { useEffect, useRef } from "react";
import { useLocation } from "react-router-dom";

export function ScrollToTop() {
  const { pathname, search, key } = useLocation();
  const prevRef = useRef({
    pathname,
    search,
    key,
    catalogCategorySlug: new URLSearchParams(search).get("categorySlug") || "",
    catalogQuery: new URLSearchParams(search).get("q") || "",
  });

  useEffect(() => {
    const params = new URLSearchParams(search);
    const catalogCategorySlug = params.get("categorySlug") || "";
    const catalogQuery = params.get("q") || "";

    const prev = prevRef.current;
    const pathnameChanged = pathname !== prev.pathname;
    const catalogPrimaryChanged =
      pathname === "/catalogo" &&
      (catalogCategorySlug !== prev.catalogCategorySlug ||
        catalogQuery !== prev.catalogQuery);
    const sameRouteExplicitClick =
      pathname === prev.pathname && search === prev.search && key !== prev.key;

    if (pathnameChanged || catalogPrimaryChanged || sameRouteExplicitClick) {
      window.scrollTo(0, 0);
    }

    prevRef.current = {
      pathname,
      search,
      key,
      catalogCategorySlug,
      catalogQuery,
    };
  }, [pathname, search, key]);

  return null;
}
