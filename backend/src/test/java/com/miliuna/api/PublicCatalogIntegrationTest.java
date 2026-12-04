package com.miliuna.api;

import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PublicCatalogIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    private MockMvc mockMvc;
    private Store publicStore;
    private Merchant merchant1;
    private Merchant merchant2;
    private Category catCeramica;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();

        // Use an isolated store slug so tests are completely deterministic
        Store s = new Store();
        s.setName("Tienda Pública Test");
        s.setSlug("tienda-publica-" + UUID.randomUUID());
        s.setOperationalMode(OperationalMode.ONLINE_OPEN);
        this.publicStore = storeRepository.saveAndFlush(s);

        Merchant m1 = new Merchant();
        m1.setDisplayName("Alfa Cerámica");
        this.merchant1 = merchantRepository.saveAndFlush(m1);

        StoreMerchant sm1 = new StoreMerchant();
        sm1.setStoreId(publicStore.getId());
        sm1.setMerchantId(merchant1.getId());
        sm1.setSkuPrefix("ALF");
        sm1.setActive(true);
        storeMerchantRepository.saveAndFlush(sm1);

        Merchant m2 = new Merchant();
        m2.setDisplayName("Beta Velas");
        this.merchant2 = merchantRepository.saveAndFlush(m2);

        StoreMerchant sm2 = new StoreMerchant();
        sm2.setStoreId(publicStore.getId());
        sm2.setMerchantId(merchant2.getId());
        sm2.setSkuPrefix("BET");
        sm2.setActive(true);
        storeMerchantRepository.saveAndFlush(sm2);

        Category c1 = new Category();
        c1.setStoreId(publicStore.getId());
        c1.setName("Cerámica Artesanal");
        c1.setSlug("ceramica");
        c1.setActive(true);
        this.catCeramica = categoryRepository.saveAndFlush(c1);
    }

    @Test
    void shouldFilterByMerchantsCategorySlugSearchOutOfStockVisibilityImageApprovalGatingAndAllowBrowsingWhilePaused() throws Exception {
        // Product 1: In stock, image PENDING_APPROVAL -> imageUrl must be hidden (null)
        Product p1 = new Product();
        p1.setStoreId(publicStore.getId());
        p1.setMerchantId(merchant1.getId());
        p1.setCategoryId(catCeramica.getId());
        p1.setSku("ALF-TAZA1");
        p1.setName("Taza Astral");
        p1.setUnitPrice(new BigDecimal("12000.00"));
        p1.setStockAvailable(3);
        p1.setChannelVisibility(ChannelVisibility.BOTH);
        p1.setImageUrl("https://cdn.example.com/pending.jpg");
        p1.setImageStatus(ImageStatus.PENDING_APPROVAL);
        p1.setActive(true);
        p1 = productRepository.saveAndFlush(p1);

        // Product 2: Out of stock (stockAvailable = 0), image APPROVED -> imageUrl must be exposed, inStock = false
        Product p2 = new Product();
        p2.setStoreId(publicStore.getId());
        p2.setMerchantId(merchant2.getId());
        p2.setCategoryId(catCeramica.getId());
        p2.setSku("BET-TAZA2");
        p2.setName("Taza Luna");
        p2.setUnitPrice(new BigDecimal("15000.00"));
        p2.setStockAvailable(0);
        p2.setChannelVisibility(ChannelVisibility.WEB_ONLY);
        p2.setImageUrl("https://cdn.example.com/approved.jpg");
        p2.setImageStatus(ImageStatus.APPROVED);
        p2.setActive(true);
        p2 = productRepository.saveAndFlush(p2);

        // Product 3: POS_ONLY -> never shown in public catalog
        Product p3 = new Product();
        p3.setStoreId(publicStore.getId());
        p3.setMerchantId(merchant1.getId());
        p3.setCategoryId(catCeramica.getId());
        p3.setSku("ALF-POS");
        p3.setName("Taza Solo Local");
        p3.setUnitPrice(new BigDecimal("9000.00"));
        p3.setStockAvailable(10);
        p3.setChannelVisibility(ChannelVisibility.POS_ONLY);
        p3.setActive(true);
        productRepository.saveAndFlush(p3);

        // 1. Default listing shows both BOTH and WEB_ONLY products (including stock_available = 0), sorted by price,asc
        mockMvc.perform(get("/api/v1/public/catalog/products")
                        .header("X-Store-Slug", publicStore.getSlug())
                        .param("merchantIds", merchant1.getId() + "," + merchant2.getId())
                        .param("categorySlug", "ceramica")
                        .param("q", "taza")
                        .param("sort", "price,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].sku").value("ALF-TAZA1"))
                .andExpect(jsonPath("$.content[0].inStock").value(true))
                .andExpect(jsonPath("$.content[0].imageUrl").value(nullValue()))
                .andExpect(jsonPath("$.content[1].sku").value("BET-TAZA2"))
                .andExpect(jsonPath("$.content[1].stockAvailable").value(0))
                .andExpect(jsonPath("$.content[1].inStock").value(false))
                .andExpect(jsonPath("$.content[1].imageUrl").value("https://cdn.example.com/approved.jpg"));

        // 2. When onlyInStock=true, out-of-stock product disappears
        mockMvc.perform(get("/api/v1/public/catalog/products")
                        .header("X-Store-Slug", publicStore.getSlug())
                        .param("onlyInStock", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value("ALF-TAZA1"));

        // 3. After approving p1's image, public product detail exposes imageUrl
        p1.setImageStatus(ImageStatus.APPROVED);
        productRepository.saveAndFlush(p1);

        mockMvc.perform(get("/api/v1/public/catalog/products/" + p1.getId())
                        .header("X-Store-Slug", publicStore.getSlug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/pending.jpg"));

        // 4. Pause store (POS_OPEN_WEB_PAUSED) and verify public catalog endpoints remain 200 OK (not 423 Locked)
        publicStore.setOperationalMode(OperationalMode.POS_OPEN_WEB_PAUSED);
        storeRepository.saveAndFlush(publicStore);

        mockMvc.perform(get("/api/v1/public/catalog/products")
                        .header("X-Store-Slug", publicStore.getSlug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        mockMvc.perform(get("/api/v1/public/catalog/categories")
                        .header("X-Store-Slug", publicStore.getSlug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].slug").value("ceramica"));

        mockMvc.perform(get("/api/v1/public/catalog/merchants")
                        .header("X-Store-Slug", publicStore.getSlug()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].brandName").value("Alfa Cerámica"))
                .andExpect(jsonPath("$[1].brandName").value("Beta Velas"));
    }
}
