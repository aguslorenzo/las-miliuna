import { useEffect, useState } from "react";
import { X, Plus, Pencil, Check, Loader2, AlertCircle, Tag, Power } from "lucide-react";
import {
  listAdminCategories,
  createAdminCategory,
  updateAdminCategory,
  deactivateAdminCategory,
} from "../../api/adminApi";

export function CategoriesModal({ open, onClose, onChanged }) {
  const [categories, setCategories] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [newName, setNewName] = useState("");
  const [creating, setCreating] = useState(false);

  const [editingId, setEditingId] = useState(null);
  const [editingName, setEditingName] = useState("");
  const [editingSlug, setEditingSlug] = useState("");
  const [savingId, setSavingId] = useState(null);

  const loadCategories = async () => {
    setLoading(true);
    setError("");
    try {
      const data = await listAdminCategories();
      setCategories(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err?.detail || "No pudimos cargar las categorías.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    if (open) {
      loadCategories();
      setNewName("");
      setEditingId(null);
    }
  }, [open]);

  if (!open) {
    return null;
  }

  const handleCreate = async (e) => {
    e.preventDefault();
    if (!newName.trim() || creating) return;

    setCreating(true);
    setError("");
    try {
      await createAdminCategory({ name: newName.trim(), isActive: true });
      setNewName("");
      await loadCategories();
      onChanged?.();
    } catch (err) {
      setError(err?.detail || "No pudimos crear la categoría.");
    } finally {
      setCreating(false);
    }
  };

  const startEdit = (cat) => {
    setEditingId(cat.id);
    setEditingName(cat.name);
    setEditingSlug(cat.slug);
    setError("");
  };

  const cancelEdit = () => {
    setEditingId(null);
    setEditingName("");
    setEditingSlug("");
  };

  const handleSaveEdit = async (cat) => {
    if (!editingName.trim() || savingId) return;
    setSavingId(cat.id);
    setError("");
    try {
      const payload = { name: editingName.trim() };
      if (editingSlug.trim() && editingSlug.trim() !== cat.slug) {
        payload.slug = editingSlug.trim();
      }
      await updateAdminCategory(cat.id, payload);
      cancelEdit();
      await loadCategories();
      onChanged?.();
    } catch (err) {
      setError(err?.detail || "No pudimos actualizar la categoría.");
    } finally {
      setSavingId(null);
    }
  };

  const handleToggleActive = async (cat) => {
    if (savingId) return;
    setSavingId(cat.id);
    setError("");
    try {
      if (cat.isActive) {
        await deactivateAdminCategory(cat.id);
      } else {
        await updateAdminCategory(cat.id, { isActive: true });
      }
      await loadCategories();
      onChanged?.();
    } catch (err) {
      setError(err?.detail || "No pudimos cambiar el estado de la categoría.");
    } finally {
      setSavingId(null);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-neutral-700/45 backdrop-blur-[1px]">
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="categories-modal-title"
        className="w-full max-w-xl bg-white rounded-2xl shadow-xl border border-neutral-100 max-h-[88vh] flex flex-col overflow-hidden"
      >
        {/* Header */}
        <div className="px-6 py-4 bg-primary-400 text-white flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Tag className="w-4 h-4" />
            <h2 id="categories-modal-title" className="font-heading text-base font-bold">
              Gestionar Categorías
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-primary-500 transition-colors cursor-pointer"
            aria-label="Cerrar modal"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="p-6 space-y-4 overflow-y-auto">
          {error && (
            <div
              role="alert"
              className="flex items-start gap-2 p-3 rounded-xl bg-accent-red-100 border border-accent-red-200 text-accent-red-600 text-xs"
            >
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          {/* Create form */}
          <form onSubmit={handleCreate} className="flex gap-2">
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Nueva categoría (ej. Cerámica, Velas, Textil...)"
              maxLength={120}
              className="flex-1 px-3 py-2 text-sm rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400"
            />
            <button
              type="submit"
              disabled={!newName.trim() || creating}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs font-bold text-white bg-primary-400 hover:bg-primary-500 disabled:opacity-50 transition-colors cursor-pointer shrink-0"
            >
              {creating ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <Plus className="w-4 h-4" />
              )}
              Crear
            </button>
          </form>

          {/* List */}
          {loading ? (
            <div className="py-10 flex items-center justify-center text-neutral-400 text-xs gap-2">
              <Loader2 className="w-4 h-4 animate-spin" />
              Cargando categorías...
            </div>
          ) : categories.length === 0 ? (
            <div className="py-8 text-center text-xs text-neutral-400 border border-dashed border-neutral-200 rounded-xl">
              Todavía no hay categorías creadas.
            </div>
          ) : (
            <div className="divide-y divide-neutral-100 border border-neutral-100 rounded-xl overflow-hidden">
              {categories.map((cat) => {
                const isEditing = editingId === cat.id;
                const isBusy = savingId === cat.id;

                return (
                  <div
                    key={cat.id}
                    className="px-4 py-3 flex items-center justify-between gap-3 bg-white hover:bg-neutral-50/70"
                  >
                    {isEditing ? (
                      <div className="flex-1 grid grid-cols-1 sm:grid-cols-2 gap-2">
                        <input
                          type="text"
                          value={editingName}
                          onChange={(e) => setEditingName(e.target.value)}
                          maxLength={120}
                          className="px-2.5 py-1.5 text-xs rounded-lg border border-primary-300 focus:outline-none"
                          placeholder="Nombre"
                        />
                        <input
                          type="text"
                          value={editingSlug}
                          onChange={(e) => setEditingSlug(e.target.value)}
                          maxLength={120}
                          className="px-2.5 py-1.5 text-xs rounded-lg border border-neutral-200 focus:outline-none"
                          placeholder="Slug (opcional)"
                        />
                      </div>
                    ) : (
                      <div className="min-w-0">
                        <div className="flex items-center gap-2">
                          <span
                            className={`text-sm font-semibold truncate ${
                              cat.isActive ? "text-neutral-700" : "text-neutral-400 line-through"
                            }`}
                          >
                            {cat.name}
                          </span>
                          <span
                            className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                              cat.isActive
                                ? "bg-accent-green-100 text-accent-green-700"
                                : "bg-neutral-100 text-neutral-500"
                            }`}
                          >
                            {cat.isActive ? "Activa" : "Inactiva"}
                          </span>
                        </div>
                        <p className="text-[11px] text-neutral-400 font-mono">/{cat.slug}</p>
                      </div>
                    )}

                    <div className="flex items-center gap-1.5 shrink-0">
                      {isEditing ? (
                        <>
                          <button
                            type="button"
                            onClick={() => handleSaveEdit(cat)}
                            disabled={isBusy}
                            className="p-1.5 rounded-lg bg-accent-green-100 text-accent-green-700 hover:bg-accent-green-200 cursor-pointer"
                            title="Guardar"
                          >
                            {isBusy ? (
                              <Loader2 className="w-3.5 h-3.5 animate-spin" />
                            ) : (
                              <Check className="w-3.5 h-3.5" />
                            )}
                          </button>
                          <button
                            type="button"
                            onClick={cancelEdit}
                            disabled={isBusy}
                            className="p-1.5 rounded-lg bg-neutral-100 text-neutral-500 hover:bg-neutral-200 cursor-pointer"
                            title="Cancelar"
                          >
                            <X className="w-3.5 h-3.5" />
                          </button>
                        </>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => startEdit(cat)}
                            disabled={isBusy}
                            className="p-1.5 rounded-lg text-neutral-400 hover:text-primary-500 hover:bg-primary-50 transition-colors cursor-pointer"
                            title="Editar categoría"
                          >
                            <Pencil className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleToggleActive(cat)}
                            disabled={isBusy}
                            className={`p-1.5 rounded-lg transition-colors cursor-pointer ${
                              cat.isActive
                                ? "text-neutral-400 hover:text-accent-red-500 hover:bg-accent-red-100/60"
                                : "text-neutral-400 hover:text-accent-green-600 hover:bg-accent-green-100/60"
                            }`}
                            title={cat.isActive ? "Desactivar categoría" : "Reactivar categoría"}
                          >
                            {isBusy ? (
                              <Loader2 className="w-3.5 h-3.5 animate-spin" />
                            ) : (
                              <Power className="w-3.5 h-3.5" />
                            )}
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
