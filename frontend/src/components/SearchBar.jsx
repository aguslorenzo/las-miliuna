import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { Search } from "lucide-react";

export function SearchBar() {
  const navigate = useNavigate();
  const location = useLocation();
  const [query, setQuery] = useState("");

  useEffect(() => {
    const params = new URLSearchParams(location.search);
    setQuery(params.get("q") || "");
  }, [location.search]);

  const handleSubmit = (e) => {
    e.preventDefault();
    const trimmed = query.trim();
    const params = new URLSearchParams(
      location.pathname === "/catalogo" ? location.search : "",
    );

    if (trimmed) {
      params.set("q", trimmed);
    } else {
      params.delete("q");
    }
    params.delete("page");

    const qs = params.toString();
    navigate(`/catalogo${qs ? `?${qs}` : ""}`);
  };

  return (
    <form onSubmit={handleSubmit} className="w-full max-w-xs relative">
      <input
        type="text"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        placeholder="¿Qué estás buscando?"
        aria-label="Buscar productos"
        className="w-full py-2 pl-4 pr-10 bg-neutral-100 text-neutral-700 placeholder:text-neutral-700 focus:outline-none focus:ring-2 focus:ring-blue-500 rounded-full text-xs sm:text-sm"
      />
      <button
        type="submit"
        aria-label="Buscar"
        className="absolute right-3 top-1/2 -translate-y-1/2 text-neutral-500 hover:text-neutral-800 cursor-pointer"
      >
        <Search className="w-4 h-4" />
      </button>
    </form>
  );
}
