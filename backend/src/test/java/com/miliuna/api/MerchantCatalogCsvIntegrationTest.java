package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MerchantCatalogCsvIntegrationTest extends AbstractIntegrationTest {

    private static final Charset WINDOWS_1252 = Charset.forName("Windows-1252");

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private Store defaultStore;
    private String adminToken;
    private Merchant testMerchant;
    private String skuPrefix;
    private Category ceramicCategory;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        this.skuPrefix = "CSV" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName("Emprendedor CSV " + skuPrefix);
        this.testMerchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(testMerchant.getId());
        sm.setSkuPrefix(skuPrefix);
        storeMerchantRepository.saveAndFlush(sm);

        String catToken = UUID.randomUUID().toString().substring(0, 5).toLowerCase();
        Category cat = new Category();
        cat.setStoreId(defaultStore.getId());
        cat.setName("Cerámica " + catToken);
        cat.setSlug("ceramica-" + catToken);
        this.ceramicCategory = categoryRepository.saveAndFlush(cat);
    }

    @Test
    void shouldImportWindows1252SemicolonCsvSupportAddAndOverwriteModesAndReimportExportedUtf8BomCsv() throws Exception {
        String csvContent = "Código;Detalle;Cantidad;Precio Unitario;Categoría\r\n"
                + "C1;Taza Cerámica Artesanal;4;$ 10.000;" + ceramicCategory.getName() + "\r\n"
                + ";;;;\r\n"
                + skuPrefix + "-C2;Plato Hondo Diseño;2;12.500,50;\r\n";

        MockMultipartFile win1252File = new MockMultipartFile(
                "file",
                "planilla-excel.csv",
                "text/csv",
                csvContent.getBytes(WINDOWS_1252)
        );

        // 1. Initial import (overwriteMode=false default)
        mockMvc.perform(multipart("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .file(win1252File)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProcessedRows").value(2))
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.updatedCount").value(0));

        Product p1 = productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), skuPrefix + "-C1").orElseThrow();
        Product p2 = productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), skuPrefix + "-C2").orElseThrow();

        assertThat(p1.getName()).isEqualTo("Taza Cerámica Artesanal");
        assertThat(p1.getStockAvailable()).isEqualTo(4);
        assertThat(p1.getInitialQuantity()).isEqualTo(4);
        assertThat(p1.getUnitPrice()).isEqualByComparingTo("10000.00");
        assertThat(p1.getCategoryId()).isEqualTo(ceramicCategory.getId());

        assertThat(p2.getStockAvailable()).isEqualTo(2);
        assertThat(p2.getUnitPrice()).isEqualByComparingTo("12500.50");

        // 2. Second import with overwriteMode=false (adds stock: 4 + 3 = 7) and updates price to $ 12.500 -> 12500.00
        String sumCsv = "Código;Detalle;Cantidad;Precio Unitario\r\n"
                + "C1;Taza Cerámica Artesanal;3;$ 12.500\r\n";
        MockMultipartFile sumFile = new MockMultipartFile(
                "file", "suma.csv", "text/csv", sumCsv.getBytes(WINDOWS_1252)
        );

        mockMvc.perform(multipart("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .file(sumFile)
                        .param("overwriteMode", "false")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(1));

        p1 = productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), skuPrefix + "-C1").orElseThrow();
        assertThat(p1.getStockAvailable()).isEqualTo(7);
        assertThat(p1.getInitialQuantity()).isEqualTo(7);
        assertThat(p1.getUnitPrice()).isEqualByComparingTo("12500.00");

        // 3. Simulate stock_reserved = 2 on p1, then import with overwriteMode=true (Cantidad = 10) -> stock_available = 10, stock_reserved = 2 untouched
        p1.setStockReserved(2);
        productRepository.saveAndFlush(p1);

        String overwriteCsv = "Código,Detalle,Cantidad,Precio Unitario\r\n"
                + skuPrefix + "-C1,Taza Cerámica Artesanal,10,12500.50\r\n";
        MockMultipartFile overwriteFile = new MockMultipartFile(
                "file", "overwrite.csv", "text/csv", overwriteCsv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .file(overwriteFile)
                        .param("overwriteMode", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overwriteMode").value(true))
                .andExpect(jsonPath("$.updatedCount").value(1));

        p1 = productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), skuPrefix + "-C1").orElseThrow();
        assertThat(p1.getStockAvailable()).isEqualTo(10);
        assertThat(p1.getStockReserved()).isEqualTo(2);
        assertThat(p1.getUnitPrice()).isEqualByComparingTo("12500.50");

        // 4. Export CSV (verifying UTF-8 BOM 0xEF 0xBB 0xBF) and re-import idempotently with overwriteMode=true
        MvcResult exportResult = mockMvc.perform(get("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        byte[] exportedBytes = exportResult.getResponse().getContentAsByteArray();
        assertThat(exportedBytes.length).isGreaterThan(3);
        assertThat(exportedBytes[0]).isEqualTo((byte) 0xEF);
        assertThat(exportedBytes[1]).isEqualTo((byte) 0xBB);
        assertThat(exportedBytes[2]).isEqualTo((byte) 0xBF);

        MockMultipartFile reimportFile = new MockMultipartFile(
                "file", "exported.csv", "text/csv", exportedBytes
        );

        mockMvc.perform(multipart("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .file(reimportFile)
                        .param("overwriteMode", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProcessedRows").value(2))
                .andExpect(jsonPath("$.createdCount").value(0))
                .andExpect(jsonPath("$.updatedCount").value(2));

        List<Product> merchantProducts = productRepository
                .findByStoreIdAndMerchantIdAndActiveTrueOrderBySkuAsc(defaultStore.getId(), testMerchant.getId());
        assertThat(merchantProducts).hasSize(2);
        assertThat(merchantProducts.get(0).getSku()).isEqualTo(skuPrefix + "-C1");
        assertThat(merchantProducts.get(1).getSku()).isEqualTo(skuPrefix + "-C2");
    }

    @Test
    void shouldRejectAllOrNothingWith422AndRowErrorsOnDuplicateSkuUnknownCategoryCrossMerchantSkuOrInvalidPrice() throws Exception {
        // Create another merchant and a product with SKU matching testMerchant's prefix to test cross-merchant collision
        Merchant otherMerchant = new Merchant();
        otherMerchant.setDisplayName("Otro Emprendedor");
        otherMerchant = merchantRepository.saveAndFlush(otherMerchant);

        Product foreignProduct = new Product();
        foreignProduct.setStoreId(defaultStore.getId());
        foreignProduct.setMerchantId(otherMerchant.getId());
        foreignProduct.setSku(skuPrefix + "-TAKEN");
        foreignProduct.setName("Producto de Otro Emprendedor");
        foreignProduct.setUnitPrice(new BigDecimal("5000.00"));
        foreignProduct.setStockAvailable(1);
        productRepository.saveAndFlush(foreignProduct);

        String invalidCsv = "Código;Detalle;Cantidad;Precio Unitario;Categoría\r\n"
                + "C1;Producto Válido 1;5;$ 10.000;\r\n"
                + skuPrefix + "-C1;Duplicado Mismo Archivo;3;$ 10.000;\r\n"
                + "C2;Categoría Inexistente;2;$ 8.000;Joyería Astral Inexistente\r\n"
                + "TAKEN;Colisión Otro Emprendedor;1;$ 9.000;\r\n"
                + "C3;Precio Inválido;-2;abc;\r\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "errores.csv", "text/csv", invalidCsv.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/admin/merchants/" + testMerchant.getId() + "/catalog/csv")
                        .file(file)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.errorCode").value("CSV_VALIDATION_ERROR"))
                .andExpect(jsonPath("$.rowErrors").isArray())
                .andExpect(jsonPath("$.rowErrors.length()").value(5));

        // Verify all-or-nothing rollback: valid row 2 (C1) was NOT persisted
        assertThat(productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), skuPrefix + "-C1")).isEmpty();
    }
}
