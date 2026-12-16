import { useEffect, useId, useMemo, useRef, useState } from "react";
import {
  Upload,
  ImageOff,
  Trash2,
  Link2,
  ChevronDown,
  ChevronUp,
  AlertCircle,
  Clock,
} from "lucide-react";
import {
  ALLOWED_IMAGE_MIME_TYPES,
  validateImageFile,
} from "../../api/cloudinaryUpload";

function formatFileSize(bytes) {
  if (!Number.isFinite(bytes) || bytes <= 0) return "";
  if (bytes < 1024 * 1024) {
    return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  }
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function ImageUploadField({
  label,
  helperText,
  imageUrl,
  pendingFile,
  onFileSelect,
  onUrlChange,
  onClear,
  disabled = false,
  previewAspect = "square",
}) {
  const inputId = useId();
  const fileInputRef = useRef(null);
  const [failedRemoteUrl, setFailedRemoteUrl] = useState(null);
  const [fileError, setFileError] = useState("");
  const [isDragging, setIsDragging] = useState(false);
  const [showManualUrl, setShowManualUrl] = useState(false);

  // Crear y revocar ObjectURL automáticamente cuando cambia el archivo pendiente
  const localPreviewUrl = useMemo(
    () => (pendingFile ? URL.createObjectURL(pendingFile) : null),
    [pendingFile]
  );

  useEffect(() => {
    return () => {
      if (localPreviewUrl) {
        URL.revokeObjectURL(localPreviewUrl);
      }
    };
  }, [localPreviewUrl]);

  const handleSelectedFile = (file) => {
    if (!file || disabled) return;
    setFileError("");
    try {
      validateImageFile(file);
      onFileSelect(file);
    } catch (err) {
      setFileError(err?.message || "El archivo seleccionado no es válido.");
    } finally {
      if (fileInputRef.current) {
        fileInputRef.current.value = "";
      }
    }
  };

  const handleInputChange = (e) => {
    const file = e.target.files?.[0];
    if (file) {
      handleSelectedFile(file);
    }
  };

  const handleDragOver = (e) => {
    e.preventDefault();
    if (!disabled) {
      setIsDragging(true);
    }
  };

  const handleDragLeave = (e) => {
    e.preventDefault();
    setIsDragging(false);
  };

  const handleDrop = (e) => {
    e.preventDefault();
    setIsDragging(false);
    if (disabled) return;
    const file = e.dataTransfer?.files?.[0];
    if (file) {
      handleSelectedFile(file);
    }
  };

  const handleClearClick = () => {
    if (disabled) return;
    setFileError("");
    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }
    onClear();
  };

  const trimmedUrl = (imageUrl || "").trim();
  const remotePreviewFailed = Boolean(trimmedUrl && failedRemoteUrl === trimmedUrl);
  const activePreviewSrc = localPreviewUrl || (trimmedUrl && !remotePreviewFailed ? trimmedUrl : null);
  const hasAnyImage = Boolean(pendingFile || trimmedUrl);
  const previewBoxClass =
    previewAspect === "landscape" ? "w-28 h-20" : "w-20 h-20";

  return (
    <div className="space-y-2.5">
      <div className="flex items-center justify-between gap-2">
        <label
          htmlFor={inputId}
          className="block text-xs font-semibold text-neutral-600"
        >
          {label}
        </label>
        {hasAnyImage && (
          <button
            type="button"
            onClick={handleClearClick}
            disabled={disabled}
            className="inline-flex items-center gap-1 text-[11px] font-semibold text-accent-red-500 hover:text-accent-red-600 disabled:opacity-50 cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
            Quitar imagen
          </button>
        )}
      </div>

      <div
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        className={`flex flex-col sm:flex-row items-start sm:items-center gap-4 p-3.5 rounded-xl border border-dashed transition-colors ${
          isDragging
            ? "border-primary-400 bg-primary-100/40"
            : "border-neutral-200 bg-neutral-50/70"
        }`}
      >
        {/* Vista previa */}
        <div
          className={`${previewBoxClass} shrink-0 rounded-xl border border-neutral-200 bg-white overflow-hidden flex items-center justify-center text-neutral-300`}
        >
          {activePreviewSrc ? (
            <img
              src={activePreviewSrc}
              alt="Vista previa"
              onError={() => {
                if (!localPreviewUrl && trimmedUrl) {
                  setFailedRemoteUrl(trimmedUrl);
                }
              }}
              className="w-full h-full object-cover"
            />
          ) : (
            <ImageOff className="w-5 h-5" />
          )}
        </div>

        {/* Controles de selección */}
        <div className="flex-1 min-w-0 space-y-1.5">
          <div className="flex flex-wrap items-center gap-2">
            <input
              ref={fileInputRef}
              id={inputId}
              type="file"
              accept={ALLOWED_IMAGE_MIME_TYPES.join(",")}
              onChange={handleInputChange}
              disabled={disabled}
              className="hidden"
            />
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              disabled={disabled}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold text-primary-600 bg-primary-100 hover:bg-primary-200/70 disabled:opacity-50 transition-colors cursor-pointer"
            >
              <Upload className="w-3.5 h-3.5" />
              {hasAnyImage ? "Cambiar foto" : "Elegir foto"}
            </button>
            <span className="text-[11px] text-neutral-400">
              o arrastrá una imagen JPG, PNG o WebP
            </span>
          </div>

          {pendingFile ? (
            <div className="flex items-start gap-1.5 text-[11px] text-primary-600 bg-primary-100/50 border border-primary-200/60 rounded-lg px-2.5 py-1.5">
              <Clock className="w-3.5 h-3.5 shrink-0 mt-0.5" />
              <div className="min-w-0">
                <p className="font-semibold truncate">
                  {pendingFile.name}{" "}
                  <span className="font-normal text-neutral-500">
                    ({formatFileSize(pendingFile.size)})
                  </span>
                </p>
                <p className="text-neutral-500">
                  Vista previa local. La foto se optimizará y subirá al guardar los cambios.
                </p>
              </div>
            </div>
          ) : trimmedUrl ? (
            <p className="text-[11px] text-neutral-500 truncate" title={trimmedUrl}>
              Imagen actual cargada.
            </p>
          ) : (
            <p className="text-[11px] text-neutral-400">
              Se redimensiona automáticamente en tu navegador (máx. 1400 px) para una carga rápida.
            </p>
          )}
        </div>
      </div>

      {fileError && (
        <div
          role="alert"
          className="flex items-center gap-1.5 text-[11px] font-medium text-accent-red-600"
        >
          <AlertCircle className="w-3.5 h-3.5 shrink-0" />
          <span>{fileError}</span>
        </div>
      )}

      {helperText && (
        <p className="text-[11px] text-neutral-400">{helperText}</p>
      )}

      {/* Respaldo colapsable: pegar URL manual */}
      <div className="pt-0.5">
        <button
          type="button"
          onClick={() => setShowManualUrl((prev) => !prev)}
          disabled={disabled}
          className="inline-flex items-center gap-1 text-[11px] font-medium text-neutral-500 hover:text-neutral-700 cursor-pointer"
        >
          <Link2 className="w-3 h-3" />
          <span>Pegar URL de imagen manualmente</span>
          {showManualUrl ? (
            <ChevronUp className="w-3 h-3" />
          ) : (
            <ChevronDown className="w-3 h-3" />
          )}
        </button>

        {showManualUrl && (
          <div className="mt-2">
            <input
              type="url"
              value={imageUrl}
              onChange={(e) => {
                setFileError("");
                onUrlChange(e.target.value);
              }}
              disabled={disabled}
              placeholder="https://..."
              className="w-full px-3 py-2 text-xs rounded-xl border border-neutral-200 focus:outline-none focus:border-primary-400 disabled:bg-neutral-100"
            />
          </div>
        )}
      </div>
    </div>
  );
}
