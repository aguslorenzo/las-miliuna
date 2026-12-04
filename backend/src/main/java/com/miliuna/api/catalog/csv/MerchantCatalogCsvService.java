package com.miliuna.api.catalog.csv;

import com.miliuna.api.catalog.api.dto.CsvImportSummaryResponse;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.CsvRowError;
import com.miliuna.api.common.exception.CsvValidationException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class MerchantCatalogCsvService {

    private static final Charset WINDOWS_1252 = Charset.forName("Windows-1252");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final StoreContextResolver storeContextResolver;

    public MerchantCatalogCsvService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            StoreMerchantRepository storeMerchantRepository,
            StoreContextResolver storeContextResolver
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.storeMerchantRepository = storeMerchantRepository;
        this.storeContextResolver = storeContextResolver;
    }

    @Transactional(readOnly = true)
    public byte[] exportMerchantCatalogCsv(UUID merchantId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        List<Product> products = productRepository.findByStoreIdAndMerchantIdAndActiveTrueOrderBySkuAsc(storeId, merchantId);

        Set<UUID> categoryIds = products.stream()
                .map(Product::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> categoryNamesById = categoryIds.isEmpty()
                ? Map.of()
                : categoryRepository.findAllById(categoryIds).stream()
                        .collect(Collectors.toMap(Category::getId, Category::getName));

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            // Write UTF-8 BOM (0xEF, 0xBB, 0xBF)
            baos.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});

            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setHeader("Código", "Detalle", "Cantidad", "Precio Unitario", "Categoría")
                    .setRecordSeparator("\r\n")
                    .build();

            try (OutputStreamWriter writer = new OutputStreamWriter(baos, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, format)) {
                for (Product p : products) {
                    String categoryName = p.getCategoryId() != null
                            ? categoryNamesById.getOrDefault(p.getCategoryId(), "")
                            : "";
                    printer.printRecord(
                            p.getSku(),
                            p.getName(),
                            p.getStockAvailable(),
                            p.getUnitPrice().toPlainString(),
                            categoryName
                    );
                }
                printer.flush();
            }
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el archivo CSV del emprendedor.", ex);
        }
    }

    @Transactional
    public CsvImportSummaryResponse importMerchantCatalogCsv(
            UUID merchantId,
            MultipartFile file,
            boolean overwriteMode
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));

        if (file == null || file.isEmpty()) {
            throw new CsvValidationException(
                    "El archivo CSV está vacío o no fue proporcionado.",
                    List.of(new CsvRowError(1, "Archivo", "", "El archivo CSV no contiene datos"))
            );
        }

        byte[] rawBytes;
        try {
            rawBytes = file.getBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo leer el contenido del archivo CSV.", ex);
        }

        String csvText = decodeCsvBytes(rawBytes);
        if (csvText.isBlank()) {
            throw new CsvValidationException(
                    "El archivo CSV está vacío.",
                    List.of(new CsvRowError(1, "Archivo", "", "El archivo CSV no contiene filas"))
            );
        }

        char delimiter = detectDelimiter(csvText);

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(false)
                .setAllowMissingColumnNames(true)
                .build();

        List<CSVRecord> records;
        Map<String, Integer> headerIndexMap;
        try (CSVParser parser = CSVParser.parse(new StringReader(csvText), format)) {
            headerIndexMap = parser.getHeaderMap();
            records = parser.getRecords();
        } catch (IOException | IllegalArgumentException ex) {
            throw new CsvValidationException(
                    "El formato del archivo CSV es inválido.",
                    List.of(new CsvRowError(1, "Archivo", "", "No se pudo interpretar la estructura del CSV"))
            );
        }

        HeaderColumns columns = resolveHeaderColumns(headerIndexMap);

        // Preload categories of this store (matched case-insensitive by trimmed name or slug)
        List<Category> storeCategories = categoryRepository.findByStoreIdOrderByNameAsc(storeId);
        Map<String, Category> categoryLookup = new HashMap<>();
        for (Category cat : storeCategories) {
            categoryLookup.put(cat.getName().trim().toLowerCase(Locale.ROOT), cat);
            categoryLookup.put(normalizeHeaderKey(cat.getName()), cat);
            categoryLookup.put(cat.getSlug().trim().toLowerCase(Locale.ROOT), cat);
        }

        // Preload existing products of this store by uppercase SKU
        Map<String, Product> existingProductsBySku = productRepository.findByStoreId(storeId).stream()
                .collect(Collectors.toMap(
                        p -> p.getSku().toUpperCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a
                ));

        List<CsvRowError> rowErrors = new ArrayList<>();
        Map<String, Integer> seenSkusInFile = new LinkedHashMap<>();
        List<ValidatedCsvRow> validatedRows = new ArrayList<>();

        for (CSVRecord record : records) {
            if (isRecordBlank(record)) {
                continue;
            }

            int rowNumber = (int) record.getRecordNumber() + 1; // +1 for header row (1-based line in sheet)

            String rawCode = getCellValue(record, columns.codeIndex());
            String rawDetail = getCellValue(record, columns.detailIndex());
            String rawQuantity = getCellValue(record, columns.quantityIndex());
            String rawPrice = getCellValue(record, columns.priceIndex());
            String rawCategory = columns.categoryIndex() != null
                    ? getCellValue(record, columns.categoryIndex())
                    : "";

            String normalizedSku = null;
            if (rawCode == null || rawCode.isBlank()) {
                rowErrors.add(new CsvRowError(rowNumber, "Código", rawCode != null ? rawCode : "",
                        "El código (SKU) es obligatorio"));
            } else {
                try {
                    normalizedSku = SkuNormalizer.normalizeProductSku(storeMerchant.getSkuPrefix(), rawCode);
                    String skuKey = normalizedSku.toUpperCase(Locale.ROOT);
                    Integer previousRow = seenSkusInFile.putIfAbsent(skuKey, rowNumber);
                    if (previousRow != null) {
                        rowErrors.add(new CsvRowError(
                                rowNumber,
                                "Código",
                                rawCode,
                                "El SKU normalizado '" + normalizedSku + "' está duplicado dentro del archivo (visto previamente en la fila " + previousRow + ")"
                        ));
                    } else {
                        Product existing = existingProductsBySku.get(skuKey);
                        if (existing != null && !existing.getMerchantId().equals(merchantId)) {
                            rowErrors.add(new CsvRowError(
                                    rowNumber,
                                    "Código",
                                    rawCode,
                                    "El SKU '" + normalizedSku + "' ya pertenece a otro emprendedor en esta tienda"
                            ));
                        }
                    }
                } catch (IllegalArgumentException ex) {
                    rowErrors.add(new CsvRowError(rowNumber, "Código", rawCode, ex.getMessage()));
                }
            }

            String cleanedName = null;
            if (rawDetail == null || rawDetail.isBlank()) {
                rowErrors.add(new CsvRowError(rowNumber, "Detalle", rawDetail != null ? rawDetail : "",
                        "El detalle (nombre del producto) es obligatorio"));
            } else {
                cleanedName = rawDetail.trim();
                if (cleanedName.length() > 200) {
                    rowErrors.add(new CsvRowError(rowNumber, "Detalle", rawDetail,
                            "El detalle no puede superar los 200 caracteres"));
                }
            }

            Integer parsedQuantity = null;
            if (rawQuantity == null || rawQuantity.isBlank()) {
                rowErrors.add(new CsvRowError(rowNumber, "Cantidad", rawQuantity != null ? rawQuantity : "",
                        "La cantidad es obligatoria"));
            } else {
                try {
                    parsedQuantity = Integer.parseInt(rawQuantity.trim());
                    if (parsedQuantity < 0) {
                        rowErrors.add(new CsvRowError(rowNumber, "Cantidad", rawQuantity,
                                "La cantidad debe ser un número entero mayor o igual a 0"));
                    }
                } catch (NumberFormatException ex) {
                    rowErrors.add(new CsvRowError(rowNumber, "Cantidad", rawQuantity,
                            "La cantidad debe ser un número entero mayor o igual a 0"));
                }
            }

            BigDecimal parsedPrice = null;
            if (rawPrice == null || rawPrice.isBlank()) {
                rowErrors.add(new CsvRowError(rowNumber, "Precio Unitario", rawPrice != null ? rawPrice : "",
                        "El precio unitario es obligatorio"));
            } else {
                try {
                    parsedPrice = ArgentinePriceParser.parse(rawPrice);
                } catch (IllegalArgumentException ex) {
                    rowErrors.add(new CsvRowError(rowNumber, "Precio Unitario", rawPrice, ex.getMessage()));
                }
            }

            UUID resolvedCategoryId = null;
            if (rawCategory != null && !rawCategory.isBlank()) {
                String catKeyLower = rawCategory.trim().toLowerCase(Locale.ROOT);
                Category matched = categoryLookup.get(catKeyLower);
                if (matched == null) {
                    matched = categoryLookup.get(normalizeHeaderKey(rawCategory));
                }
                if (matched == null) {
                    rowErrors.add(new CsvRowError(
                            rowNumber,
                            "Categoría",
                            rawCategory,
                            "La categoría '" + rawCategory.trim() + "' no existe en la tienda"
                    ));
                } else {
                    resolvedCategoryId = matched.getId();
                }
            }

            if (normalizedSku != null && cleanedName != null && parsedQuantity != null && parsedQuantity >= 0 && parsedPrice != null) {
                validatedRows.add(new ValidatedCsvRow(
                        normalizedSku,
                        cleanedName,
                        parsedQuantity,
                        parsedPrice,
                        resolvedCategoryId
                ));
            }
        }

        if (!rowErrors.isEmpty()) {
            throw new CsvValidationException(
                    "El archivo CSV contiene " + rowErrors.size() + " error(es) de validación. No se aplicaron cambios.",
                    rowErrors
            );
        }

        int createdCount = 0;
        int updatedCount = 0;

        for (ValidatedCsvRow row : validatedRows) {
            String skuKey = row.sku().toUpperCase(Locale.ROOT);
            Product existing = existingProductsBySku.get(skuKey);

            if (existing == null) {
                Product created = new Product();
                created.setStoreId(storeId);
                created.setMerchantId(merchantId);
                created.setCategoryId(row.categoryId());
                created.setSku(row.sku());
                created.setName(row.name());
                created.setUnitPrice(row.unitPrice());
                created.setStockAvailable(row.quantity());
                created.setInitialQuantity(row.quantity());
                created.setStockReserved(0);
                created.setLowStockThreshold(2);
                created.setChannelVisibility(ChannelVisibility.BOTH);
                created.setImageStatus(ImageStatus.NONE);
                created.setActive(true);
                productRepository.save(created);
                createdCount++;
            } else {
                existing.setName(row.name());
                existing.setUnitPrice(row.unitPrice());
                if (row.categoryId() != null) {
                    existing.setCategoryId(row.categoryId());
                }
                if (overwriteMode) {
                    existing.setStockAvailable(row.quantity());
                } else {
                    existing.setStockAvailable(existing.getStockAvailable() + row.quantity());
                    existing.setInitialQuantity(existing.getInitialQuantity() + row.quantity());
                }
                existing.setActive(true);
                productRepository.save(existing);
                updatedCount++;
            }
        }

        productRepository.flush();

        return new CsvImportSummaryResponse(
                merchantId,
                storeMerchant.getSkuPrefix(),
                overwriteMode,
                validatedRows.size(),
                createdCount,
                updatedCount
        );
    }

    static String decodeCsvBytes(byte[] rawBytes) {
        int offset = 0;
        if (rawBytes.length >= 3
                && (rawBytes[0] & 0xFF) == 0xEF
                && (rawBytes[1] & 0xFF) == 0xBB
                && (rawBytes[2] & 0xFF) == 0xBF) {
            offset = 3;
        }

        ByteBuffer buffer = ByteBuffer.wrap(rawBytes, offset, rawBytes.length - offset);
        CharsetDecoder utf8Decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);

        try {
            CharBuffer decoded = utf8Decoder.decode(buffer);
            return decoded.toString();
        } catch (CharacterCodingException ex) {
            return new String(rawBytes, offset, rawBytes.length - offset, WINDOWS_1252);
        }
    }

    static char detectDelimiter(String csvText) {
        String[] lines = csvText.split("\\R");
        for (String line : lines) {
            if (line == null || line.isBlank()) {
                continue;
            }
            int semicolons = 0;
            int commas = 0;
            boolean inQuotes = false;
            for (int i = 0; i < line.length(); i++) {
                char c = line.charAt(i);
                if (c == '"') {
                    inQuotes = !inQuotes;
                } else if (!inQuotes) {
                    if (c == ';') {
                        semicolons++;
                    } else if (c == ',') {
                        commas++;
                    }
                }
            }
            return semicolons > commas ? ';' : ',';
        }
        return ',';
    }

    private HeaderColumns resolveHeaderColumns(Map<String, Integer> headerIndexMap) {
        if (headerIndexMap == null || headerIndexMap.isEmpty()) {
            throw new CsvValidationException(
                    "El archivo CSV no contiene cabeceras válidas.",
                    List.of(new CsvRowError(1, "Cabecera", "", "Faltan las columnas obligatorias del archivo CSV"))
            );
        }

        Integer codeIndex = null;
        Integer detailIndex = null;
        Integer quantityIndex = null;
        Integer priceIndex = null;
        Integer categoryIndex = null;

        for (Map.Entry<String, Integer> entry : headerIndexMap.entrySet()) {
            String key = normalizeHeaderKey(entry.getKey());
            switch (key) {
                case "codigo", "sku", "cod" -> codeIndex = entry.getValue();
                case "detalle", "nombre", "producto", "descripcion" -> detailIndex = entry.getValue();
                case "cantidad", "stock", "cant" -> quantityIndex = entry.getValue();
                case "precio unitario", "precio", "preciounitario", "valor" -> priceIndex = entry.getValue();
                case "categoria", "rubro" -> categoryIndex = entry.getValue();
                default -> {
                    // Ignore extra unrecognized columns
                }
            }
        }

        List<CsvRowError> missingHeaders = new ArrayList<>();
        if (codeIndex == null) {
            missingHeaders.add(new CsvRowError(1, "Código", "", "Falta la columna obligatoria 'Código'"));
        }
        if (detailIndex == null) {
            missingHeaders.add(new CsvRowError(1, "Detalle", "", "Falta la columna obligatoria 'Detalle'"));
        }
        if (quantityIndex == null) {
            missingHeaders.add(new CsvRowError(1, "Cantidad", "", "Falta la columna obligatoria 'Cantidad'"));
        }
        if (priceIndex == null) {
            missingHeaders.add(new CsvRowError(1, "Precio Unitario", "", "Falta la columna obligatoria 'Precio Unitario'"));
        }

        if (!missingHeaders.isEmpty()) {
            throw new CsvValidationException(
                    "El archivo CSV no contiene todas las columnas obligatorias (Código, Detalle, Cantidad, Precio Unitario).",
                    missingHeaders
            );
        }

        return new HeaderColumns(codeIndex, detailIndex, quantityIndex, priceIndex, categoryIndex);
    }

    private static String normalizeHeaderKey(String raw) {
        if (raw == null) {
            return "";
        }
        String withoutBom = raw.replace("\uFEFF", "").trim();
        String decomposed = Normalizer.normalize(withoutBom, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static boolean isRecordBlank(CSVRecord record) {
        if (record == null || record.size() == 0) {
            return true;
        }
        for (int i = 0; i < record.size(); i++) {
            String val = record.get(i);
            if (val != null && !val.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String getCellValue(CSVRecord record, int index) {
        if (index < 0 || index >= record.size()) {
            return "";
        }
        String val = record.get(index);
        return val != null ? val : "";
    }

    private record HeaderColumns(
            Integer codeIndex,
            Integer detailIndex,
            Integer quantityIndex,
            Integer priceIndex,
            Integer categoryIndex
    ) {
    }

    private record ValidatedCsvRow(
            String sku,
            String name,
            int quantity,
            BigDecimal unitPrice,
            UUID categoryId
    ) {
    }
}
