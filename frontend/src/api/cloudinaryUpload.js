import { requestMediaUploadSignature } from "./adminApi";

export const ALLOWED_IMAGE_MIME_TYPES = [
  "image/jpeg",
  "image/png",
  "image/webp",
];

const ALLOWED_IMAGE_MIME_SET = new Set(ALLOWED_IMAGE_MIME_TYPES);
const MAX_RAW_FILE_BYTES = 15 * 1024 * 1024; // 15 MB antes de comprimir
const DEFAULT_MAX_DIMENSION = 1400;
const DEFAULT_QUALITY = 0.85;

export function validateImageFile(file) {
  if (!file) {
    throw new Error("Seleccioná un archivo de imagen.");
  }
  if (!ALLOWED_IMAGE_MIME_SET.has(file.type)) {
    throw new Error("Formato no soportado. Subí una imagen JPG, PNG o WebP.");
  }
  if (file.size > MAX_RAW_FILE_BYTES) {
    throw new Error("La imagen supera el límite máximo permitido de 15 MB.");
  }
}

function loadImageElement(file) {
  return new Promise((resolve, reject) => {
    const objectUrl = URL.createObjectURL(file);
    const img = new Image();

    img.onload = () => {
      URL.revokeObjectURL(objectUrl);
      resolve(img);
    };
    img.onerror = () => {
      URL.revokeObjectURL(objectUrl);
      reject(new Error("No pudimos leer el archivo de imagen seleccionado."));
    };
    img.src = objectUrl;
  });
}

function canvasToBlob(canvas, mimeType, quality) {
  return new Promise((resolve) => {
    canvas.toBlob((blob) => resolve(blob), mimeType, quality);
  });
}

function buildOutputFilename(originalName, outputMime) {
  const baseName = (originalName || "imagen").replace(/\.[^.]+$/, "");
  if (outputMime === "image/webp") return `${baseName}.webp`;
  if (outputMime === "image/png") return `${baseName}.png`;
  return `${baseName}.jpg`;
}

/**
 * Redimensiona y comprime livianamente en cliente usando <canvas>
 * (lado mayor <= 1400px, calidad ~0.85) para reducir peso de fotos de celular.
 */
export async function compressImageFile(
  file,
  { maxDimension = DEFAULT_MAX_DIMENSION, quality = DEFAULT_QUALITY } = {}
) {
  if (typeof document === "undefined") {
    return file;
  }

  let img;
  try {
    img = await loadImageElement(file);
  } catch {
    return file;
  }

  const origWidth = img.naturalWidth || img.width;
  const origHeight = img.naturalHeight || img.height;
  if (!origWidth || !origHeight) {
    return file;
  }

  const longestSide = Math.max(origWidth, origHeight);
  const scale = longestSide > maxDimension ? maxDimension / longestSide : 1;
  const targetWidth = Math.max(1, Math.round(origWidth * scale));
  const targetHeight = Math.max(1, Math.round(origHeight * scale));

  const canvas = document.createElement("canvas");
  canvas.width = targetWidth;
  canvas.height = targetHeight;

  const ctx = canvas.getContext("2d");
  if (!ctx) {
    return file;
  }

  // Preservar transparencia convirtiendo PNG a WebP (o mantener JPEG/WebP)
  const outputMime =
    file.type === "image/png" || file.type === "image/webp"
      ? "image/webp"
      : "image/jpeg";

  if (outputMime === "image/jpeg") {
    ctx.fillStyle = "#ffffff";
    ctx.fillRect(0, 0, targetWidth, targetHeight);
  }
  ctx.drawImage(img, 0, 0, targetWidth, targetHeight);

  const compressedBlob = await canvasToBlob(canvas, outputMime, quality);
  if (!compressedBlob) {
    return file;
  }

  // Si no necesitó redimensionarse y el archivo comprimido no resultó más liviano, conservar original
  if (scale === 1 && compressedBlob.size >= file.size) {
    return file;
  }

  return new File(
    [compressedBlob],
    buildOutputFilename(file.name, compressedBlob.type || outputMime),
    { type: compressedBlob.type || outputMime }
  );
}

/**
 * Sube una imagen directamente desde el navegador hacia Cloudinary usando firma
 * temporal provista por el backend (Signed Direct Upload).
 *
 * @param {File} file Archivo seleccionado por el usuario
 * @param {"products" | "merchants"} target Carpeta lógica destino
 * @returns {Promise<{ secureUrl: string, publicId: string }>}
 */
export async function uploadImageToCloudinary(file, target) {
  validateImageFile(file);

  const optimizedFile = await compressImageFile(file);
  const sig = await requestMediaUploadSignature(target);

  const formData = new FormData();
  formData.append("file", optimizedFile);
  formData.append("api_key", sig.apiKey);
  formData.append("timestamp", String(sig.timestamp));
  formData.append("signature", sig.signature);
  formData.append("folder", sig.folder);

  // Fetch limpio hacia Cloudinary: sin Authorization del backend y sin fijar Content-Type manualmente
  let response;
  try {
    response = await fetch(sig.uploadUrl, {
      method: "POST",
      body: formData,
    });
  } catch {
    throw new Error(
      "No pudimos conectarnos con el servidor de imágenes. Verificá tu conexión e intentá nuevamente."
    );
  }

  let data = null;
  try {
    data = await response.json();
  } catch {
    data = null;
  }

  if (!response.ok || !data?.secure_url) {
    const cloudMessage = data?.error?.message;
    throw new Error(
      cloudMessage
        ? `No pudimos subir la imagen a Cloudinary: ${cloudMessage}`
        : "No pudimos subir la imagen a Cloudinary. Intentá nuevamente."
    );
  }

  return {
    secureUrl: data.secure_url,
    publicId: data.public_id || "",
  };
}
