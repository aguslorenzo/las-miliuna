package com.miliuna.api.common.seed;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantFeePayment;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;
import com.miliuna.api.store.domain.ShippingZone;
import com.miliuna.api.store.domain.ShippingZoneRepository;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Order(2)
@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final BigDecimal DEMO_COMMISSION_PCT = new BigDecimal("10.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final StoreRepository storeRepository;
    private final CategoryRepository categoryRepository;
    private final MerchantRepository merchantRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final ProductRepository productRepository;
    private final ShippingZoneRepository shippingZoneRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MerchantLedgerEntryRepository ledgerRepository;
    private final MerchantFeePaymentRepository feePaymentRepository;
    private final UserRepository userRepository;
    private final String defaultStoreSlug;
    private final String adminEmail;

    public DemoDataSeeder(
            StoreRepository storeRepository,
            CategoryRepository categoryRepository,
            MerchantRepository merchantRepository,
            StoreMerchantRepository storeMerchantRepository,
            ProductRepository productRepository,
            ShippingZoneRepository shippingZoneRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            MerchantLedgerEntryRepository ledgerRepository,
            MerchantFeePaymentRepository feePaymentRepository,
            UserRepository userRepository,
            @Value("${app.default-store-slug:las-mili-y-una}") String defaultStoreSlug,
            @Value("${app.seeder.admin-email:admin@lasmiliyuna.com}") String adminEmail
    ) {
        this.storeRepository = storeRepository;
        this.categoryRepository = categoryRepository;
        this.merchantRepository = merchantRepository;
        this.storeMerchantRepository = storeMerchantRepository;
        this.productRepository = productRepository;
        this.shippingZoneRepository = shippingZoneRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.ledgerRepository = ledgerRepository;
        this.feePaymentRepository = feePaymentRepository;
        this.userRepository = userRepository;
        this.defaultStoreSlug = defaultStoreSlug;
        this.adminEmail = adminEmail;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedDemoData();
    }

    @Transactional
    public void seedDemoData() {
        Store store = storeRepository.findBySlug(defaultStoreSlug).orElse(null);
        if (store == null) {
            log.warn("DemoDataSeeder: Default store '{}' not found, skipping demo seed.", defaultStoreSlug);
            return;
        }
        UUID storeId = store.getId();
        String resolvedAdminEmail = adminEmail == null ? "admin@lasmiliyuna.com" : adminEmail.trim().toLowerCase();
        UUID adminUserId = userRepository.findByEmailIgnoreCase(resolvedAdminEmail)
                .map(User::getId)
                .orElse(null);

        // 1. Categories
        Map<String, Category> categories = new LinkedHashMap<>();
        categories.put("ceramica", ensureCategory(storeId, "Cerámica", "ceramica"));
        categories.put("textiles", ensureCategory(storeId, "Textiles", "textiles"));
        categories.put("velas-aromas", ensureCategory(storeId, "Velas & Aromas", "velas-aromas"));
        categories.put("deco-hogar", ensureCategory(storeId, "Deco & Hogar", "deco-hogar"));
        categories.put("cosmetica-natural", ensureCategory(storeId, "Cosmética Natural", "cosmetica-natural"));

        // 2. Merchants with public profile & contactPhone (including backfill for existing rows)
        Map<String, UUID> merchants = new LinkedHashMap<>();
        merchants.put("ANA", ensureMerchant(
                storeId, "Cerámicas Ana", "ANA",
                "Piezas utilitarias y decorativas modeladas a mano en torno alfarero. Cada esmalte es único y cocido en alta temperatura.",
                "https://images.unsplash.com/photo-1565193566173-7a0ee3dbe261?auto=format&fit=crop&w=600&q=80",
                "Tandil, Bs. As.", "@ceramicasana", "+54 9 2494-510101",
                DEMO_COMMISSION_PCT
        ));
        merchants.put("TEJ", ensureMerchant(
                storeId, "Tejidos Deco", "TEJ",
                "Diseños en telar y crochet para vestir los espacios de calidez con fibras naturales y nobles.",
                "https://images.unsplash.com/photo-1584100936595-c0654b55a2e2?auto=format&fit=crop&w=600&q=80",
                "Tandil, Bs. As.", "@tejidosdeco", "+54 9 2494-520202",
                DEMO_COMMISSION_PCT
        ));
        merchants.put("VEL", ensureMerchant(
                storeId, "Velas Luz", "VEL",
                "Velas de cera de soja 100% ecológicas con aceites esenciales puros para iluminar tus momentos.",
                "https://images.unsplash.com/photo-1603006905003-be475563bc59?auto=format&fit=crop&w=600&q=80",
                "Olavarría, Bs. As.", "@velasluz", "+54 9 2284-530303",
                DEMO_COMMISSION_PCT
        ));
        merchants.put("BOT", ensureMerchant(
                storeId, "Botánica Viva", "BOT",
                "Objetos de madera recuperada, cuadros botánicos y macetas artesanales para llenar de vida tu hogar.",
                "https://images.unsplash.com/photo-1485955900006-10f4d324d411?auto=format&fit=crop&w=600&q=80",
                "Azul, Bs. As.", "@botanicaviva", "+54 9 2281-540404",
                DEMO_COMMISSION_PCT
        ));
        merchants.put("MAR", ensureMerchant(
                storeId, "Aromas del Campo", "MAR",
                "Jabones botánicos, bálsamos y brumas corporales elaborados con hierbas de las sierras.",
                "https://images.unsplash.com/photo-1608248597266-c89050df9c15?auto=format&fit=crop&w=600&q=80",
                "Tandil, Bs. As.", "@aromasdelcampo", "+54 9 2494-550505",
                DEMO_COMMISSION_PCT
        ));

        // 3. Products (includes stockAvailable = 0 and stockAvailable = 1 for demoing badges & 409)
        Map<String, Product> products = new LinkedHashMap<>();
        products.put("ANA-JAR01", ensureProduct(storeId, merchants.get("ANA"), categories.get("ceramica").getId(),
                "ANA-JAR01", "Jarrón Artesanal Terracota",
                "Jarrón modelado a mano en gres con esmalte mate natural.",
                new BigDecimal("28500.00"), 6,
                "https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=600&q=80"));
        products.put("ANA-TAZ02", ensureProduct(storeId, merchants.get("ANA"), categories.get("ceramica").getId(),
                "ANA-TAZ02", "Taza Cerámica Rústica",
                "Taza de 300ml con textura moteada apta microondas.",
                new BigDecimal("14900.00"), 12,
                "https://images.unsplash.com/photo-1514432324607-a09d9b4aefdd?auto=format&fit=crop&w=600&q=80"));
        products.put("ANA-CUE03", ensureProduct(storeId, merchants.get("ANA"), categories.get("ceramica").getId(),
                "ANA-CUE03", "Cuenco Esmaltado Único",
                "Pieza única esmaltada a mano ideal para desayuno o picadas.",
                new BigDecimal("16200.00"), 1,
                "https://images.unsplash.com/photo-1610701596007-11502861dcfa?auto=format&fit=crop&w=600&q=80"));
        products.put("TEJ-MAN01", ensureProduct(storeId, merchants.get("TEJ"), categories.get("textiles").getId(),
                "TEJ-MAN01", "Manta Tejida Nido",
                "Manta tejida en algodón peinado crudo de 140x200cm.",
                new BigDecimal("54000.00"), 4,
                "https://images.unsplash.com/photo-1606744888344-493238951221?auto=format&fit=crop&w=600&q=80"));
        products.put("TEJ-ALM02", ensureProduct(storeId, merchants.get("TEJ"), categories.get("textiles").getId(),
                "TEJ-ALM02", "Almohadón Bordado Sierra",
                "Funda en lienzo natural bordada a mano con relleno incluido.",
                new BigDecimal("24500.00"), 8,
                "https://images.unsplash.com/photo-1584100936595-c0654b55a2e2?auto=format&fit=crop&w=600&q=80"));
        products.put("TEJ-IND03", ensureProduct(storeId, merchants.get("TEJ"), categories.get("textiles").getId(),
                "TEJ-IND03", "Individuales de Yute x2",
                "Set de 2 individuales tejidos en fibra de yute natural.",
                new BigDecimal("18000.00"), 0,
                "https://images.unsplash.com/photo-1595515106969-1ce29566ff1c?auto=format&fit=crop&w=600&q=80"));
        products.put("VEL-SOJ01", ensureProduct(storeId, merchants.get("VEL"), categories.get("velas-aromas").getId(),
                "VEL-SOJ01", "Vela Soja & Botánica Lavanda",
                "Vela aromática de cera de soja en frasco ámbar reutilizable.",
                new BigDecimal("13500.00"), 15,
                "https://images.unsplash.com/photo-1603006905003-be475563bc59?auto=format&fit=crop&w=600&q=80"));
        products.put("VEL-DIF02", ensureProduct(storeId, merchants.get("VEL"), categories.get("velas-aromas").getId(),
                "VEL-DIF02", "Difusor de Varillas Cítrico",
                "Difusor ambiental de 250ml con notas de bergamota y té verde.",
                new BigDecimal("15800.00"), 9,
                "https://images.unsplash.com/photo-1602928321679-560bb453f190?auto=format&fit=crop&w=600&q=80"));
        products.put("BOT-CUA01", ensureProduct(storeId, merchants.get("BOT"), categories.get("deco-hogar").getId(),
                "BOT-CUA01", "Cuadro Botánico Madera",
                "Lámina botánica impresa en papel algodón con marco de petiribí.",
                new BigDecimal("32000.00"), 5,
                "https://images.unsplash.com/photo-1513519245088-0e12902e5a38?auto=format&fit=crop&w=600&q=80"));
        products.put("BOT-MAC02", ensureProduct(storeId, merchants.get("BOT"), categories.get("deco-hogar").getId(),
                "BOT-MAC02", "Maceta Colgante Nórdica",
                "Maceta minimalista con soporte de cordón de algodón.",
                new BigDecimal("19500.00"), 7,
                "https://images.unsplash.com/photo-1485955900006-10f4d324d411?auto=format&fit=crop&w=600&q=80"));
        products.put("MAR-JAB01", ensureProduct(storeId, merchants.get("MAR"), categories.get("cosmetica-natural").getId(),
                "MAR-JAB01", "Set Jabones Naturales x3",
                "Jabones artesanales de avena, caléndula y lavanda.",
                new BigDecimal("12800.00"), 10,
                "https://images.unsplash.com/photo-1607006344380-b6775a0824a7?auto=format&fit=crop&w=600&q=80"));
        products.put("MAR-BRU02", ensureProduct(storeId, merchants.get("MAR"), categories.get("cosmetica-natural").getId(),
                "MAR-BRU02", "Bruma Textil & Corporal Romero",
                "Agua floral destilada con aceites esenciales de romero y menta.",
                new BigDecimal("11400.00"), 0,
                null));

        // 4. Shipping zones
        ensureShippingZone(storeId, "Tandil Centro y Barrios", "7000", new BigDecimal("2500.00"), 100);
        ensureShippingZone(storeId, "Zona Serrana (Olavarría / Azul / Ayacucho)", "7150,7300,7400", new BigDecimal("4800.00"), 80);
        ensureShippingZone(storeId, "CABA y GBA", "1000-1999", new BigDecimal("6500.00"), 50);
        ensureShippingZone(storeId, "Resto del País (Correo Argentino)", "*", new BigDecimal("8900.00"), 10);

        // 5. Demo orders within current calendar month AR (without altering product stockAvailable)
        seedDemoOrdersForCurrentMonth(storeId, products, adminUserId);

        // 6. Demo monthly fee payments for current billing period AR (2 paid, 3 unpaid)
        seedDemoFeesForCurrentMonth(storeId, merchants, adminUserId);

        log.info("DemoDataSeeder: Demo catalog, shipping zones, orders and monthly fees ensured for store '{}'.", defaultStoreSlug);
    }

    private void seedDemoOrdersForCurrentMonth(UUID storeId, Map<String, Product> products, UUID adminUserId) {
        LocalDate todayAr = ArgentinaTime.todayAr();
        int maxDay = todayAr.getDayOfMonth();
        String periodTag = ArgentinaTime.currentYearMonthAr().toString().replace("-", "");

        List<DemoOrderSpec> specs = List.of(
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-001", OrderChannel.IN_STORE, OrderStatus.COMPLETED,
                        PaymentMethod.CASH, FulfillmentType.STORE_PICKUP, "Sofía Martínez",
                        List.of(new DemoLineSpec("ANA-JAR01", 1), new DemoLineSpec("VEL-SOJ01", 2)),
                        BigDecimal.ZERO, null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-002", OrderChannel.IN_STORE, OrderStatus.COMPLETED,
                        PaymentMethod.CARD, FulfillmentType.STORE_PICKUP, "Martín Gómez",
                        List.of(new DemoLineSpec("TEJ-MAN01", 1)),
                        BigDecimal.ZERO, null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-003", OrderChannel.WEB, OrderStatus.COMPLETED,
                        PaymentMethod.MERCADOPAGO, FulfillmentType.SHIPPING, "Lucía Fernández",
                        List.of(new DemoLineSpec("BOT-CUA01", 1), new DemoLineSpec("MAR-JAB01", 1)),
                        new BigDecimal("2500.00"), null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-004", OrderChannel.IN_STORE, OrderStatus.COMPLETED,
                        PaymentMethod.TRANSFER_QR, FulfillmentType.STORE_PICKUP, "Valentina Ruiz",
                        List.of(new DemoLineSpec("ANA-TAZ02", 2), new DemoLineSpec("VEL-DIF02", 1)),
                        BigDecimal.ZERO, null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-005", OrderChannel.ONLINE_IG_LIVE, OrderStatus.COMPLETED,
                        PaymentMethod.TRANSFER_QR, FulfillmentType.STORE_PICKUP, "Camila Pereyra",
                        List.of(new DemoLineSpec("TEJ-ALM02", 1), new DemoLineSpec("BOT-MAC02", 1)),
                        BigDecimal.ZERO, "@camipereyra"
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-006", OrderChannel.WEB, OrderStatus.PAID_PENDING_DISPATCH,
                        PaymentMethod.MERCADOPAGO, FulfillmentType.SHIPPING, "Julieta Castro",
                        List.of(new DemoLineSpec("ANA-JAR01", 1), new DemoLineSpec("VEL-SOJ01", 1)),
                        new BigDecimal("4800.00"), null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-007", OrderChannel.IN_STORE, OrderStatus.COMPLETED,
                        PaymentMethod.CASH, FulfillmentType.STORE_PICKUP, "Agustina López",
                        List.of(new DemoLineSpec("MAR-JAB01", 2), new DemoLineSpec("VEL-SOJ01", 1)),
                        BigDecimal.ZERO, null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-008", OrderChannel.WEB, OrderStatus.PAID_PENDING_DISPATCH,
                        PaymentMethod.MERCADOPAGO, FulfillmentType.STORE_PICKUP, "Florencia Díaz",
                        List.of(new DemoLineSpec("TEJ-ALM02", 1), new DemoLineSpec("ANA-TAZ02", 1)),
                        BigDecimal.ZERO, null
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-009", OrderChannel.ONLINE_IG_LIVE, OrderStatus.COMPLETED,
                        PaymentMethod.CARD, FulfillmentType.STORE_PICKUP, "Paula Benítez",
                        List.of(new DemoLineSpec("BOT-CUA01", 1), new DemoLineSpec("BOT-MAC02", 1)),
                        BigDecimal.ZERO, "@paulabenitez"
                ),
                new DemoOrderSpec(
                        "DEMO-" + periodTag + "-010", OrderChannel.ONLINE_IG_LIVE, OrderStatus.RESERVED_IG_LIVE,
                        null, FulfillmentType.STORE_PICKUP, "Micaela Torres",
                        List.of(new DemoLineSpec("VEL-DIF02", 1)),
                        BigDecimal.ZERO, "@micatorres"
                )
        );

        int total = specs.size();
        for (int i = 0; i < total; i++) {
            DemoOrderSpec spec = specs.get(i);
            if (orderRepository.findByStoreIdAndOrderNumber(storeId, spec.orderNumber()).isPresent()) {
                continue;
            }

            int dayOfMonth = maxDay <= 1 ? 1 : 1 + ((i * (maxDay - 1)) / (total - 1));
            LocalDate orderDate = todayAr.withDayOfMonth(dayOfMonth);
            Instant timestamp = ArgentinaTime.startOfDayAr(orderDate)
                    .plusSeconds(3600L * (10 + (i % 8)) + 900L);

            BigDecimal subtotal = BigDecimal.ZERO;
            for (DemoLineSpec line : spec.lines()) {
                Product product = products.get(line.sku());
                if (product != null) {
                    subtotal = subtotal.add(product.getUnitPrice().multiply(BigDecimal.valueOf(line.quantity())));
                }
            }
            subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
            BigDecimal shipping = spec.shippingAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal totalAmount = subtotal.add(shipping).setScale(2, RoundingMode.HALF_UP);

            com.miliuna.api.order.domain.Order order = new com.miliuna.api.order.domain.Order();
            order.setStoreId(storeId);
            order.setOrderNumber(spec.orderNumber());
            order.setChannel(spec.channel());
            order.setStatus(spec.status());
            order.setPaymentMethod(spec.paymentMethod());
            order.setFulfillmentType(spec.fulfillmentType());
            order.setCustomerName(spec.customerName());
            order.setCustomerInstagram(spec.customerInstagram());
            order.setSubtotalAmount(subtotal);
            order.setShippingAmount(shipping);
            order.setDiscountAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            order.setTotalAmount(totalAmount);
            order.setPublicAccessToken("demo-token-" + spec.orderNumber().toLowerCase());
            order.setCreatedAt(timestamp);
            order.setUpdatedAt(timestamp);

            boolean isPaid = spec.status() != OrderStatus.RESERVED_IG_LIVE;
            if (isPaid) {
                order.setPaidAt(timestamp);
            } else {
                order.setReservationExpiresAt(Instant.now().minus(Duration.ofHours(6)));
            }

            com.miliuna.api.order.domain.Order savedOrder = orderRepository.save(order);

            Map<UUID, BigDecimal> merchantEarningsByOrder = new LinkedHashMap<>();
            for (DemoLineSpec line : spec.lines()) {
                Product product = products.get(line.sku());
                if (product == null) {
                    continue;
                }
                BigDecimal lineSubtotal = product.getUnitPrice()
                        .multiply(BigDecimal.valueOf(line.quantity()))
                        .setScale(2, RoundingMode.HALF_UP);
                BigDecimal commission = lineSubtotal.multiply(DEMO_COMMISSION_PCT)
                        .divide(HUNDRED, 2, RoundingMode.HALF_UP);
                BigDecimal earning = lineSubtotal.subtract(commission).setScale(2, RoundingMode.HALF_UP);

                OrderItem item = new OrderItem();
                item.setOrderId(savedOrder.getId());
                item.setProductId(product.getId());
                item.setMerchantId(product.getMerchantId());
                item.setProductNameSnapshot(product.getName());
                item.setSkuSnapshot(product.getSku());
                item.setQuantity(line.quantity());
                item.setUnitPriceSnapshot(product.getUnitPrice());
                item.setCommissionPercentageSnapshot(DEMO_COMMISSION_PCT);
                item.setSubtotalAmount(lineSubtotal);
                item.setStoreCommissionAmount(commission);
                item.setMerchantEarningAmount(earning);
                item.setCreatedAt(timestamp);
                orderItemRepository.save(item);

                if (isPaid) {
                    merchantEarningsByOrder.merge(product.getMerchantId(), earning, BigDecimal::add);
                }
            }

            if (isPaid) {
                for (Map.Entry<UUID, BigDecimal> merchantEntry : merchantEarningsByOrder.entrySet()) {
                    MerchantLedgerEntry entry = new MerchantLedgerEntry();
                    entry.setStoreId(storeId);
                    entry.setMerchantId(merchantEntry.getKey());
                    entry.setOrderId(savedOrder.getId());
                    entry.setEntryType(LedgerEntryType.SALE_CREDIT);
                    entry.setAmount(merchantEntry.getValue().setScale(2, RoundingMode.HALF_UP));
                    entry.setDescription("Venta demo " + spec.orderNumber());
                    entry.setIdempotencyKey("demo-sale:" + spec.orderNumber() + ":" + merchantEntry.getKey());
                    entry.setCreatedByUserId(adminUserId);
                    entry.setCreatedAt(timestamp);
                    ledgerRepository.save(entry);
                }
            }
        }
    }

    private void seedDemoFeesForCurrentMonth(UUID storeId, Map<String, UUID> merchants, UUID adminUserId) {
        String currentPeriod = ArgentinaTime.currentYearMonthAr().toString();
        LocalDate firstDayOfMonth = ArgentinaTime.todayAr().withDayOfMonth(1);
        Instant feePaidAt = ArgentinaTime.startOfDayAr(firstDayOfMonth).plusSeconds(3600L * 11);

        ensureDemoFeePayment(
                storeId,
                merchants.get("ANA"),
                currentPeriod,
                new BigDecimal("25000.00"),
                FeePaymentMethod.TRANSFER_QR,
                "Transferencia demo comprobante #1024",
                feePaidAt,
                adminUserId
        );
        ensureDemoFeePayment(
                storeId,
                merchants.get("TEJ"),
                currentPeriod,
                new BigDecimal("25000.00"),
                FeePaymentMethod.CASH,
                "Abonado en efectivo en el local",
                feePaidAt.plusSeconds(1800),
                adminUserId
        );
    }

    private void ensureDemoFeePayment(
            UUID storeId,
            UUID merchantId,
            String billingPeriod,
            BigDecimal amount,
            FeePaymentMethod method,
            String notes,
            Instant paidAt,
            UUID adminUserId
    ) {
        if (merchantId == null) {
            return;
        }
        if (feePaymentRepository.existsByStoreIdAndMerchantIdAndBillingPeriod(storeId, merchantId, billingPeriod)) {
            return;
        }
        MerchantFeePayment payment = new MerchantFeePayment();
        payment.setStoreId(storeId);
        payment.setMerchantId(merchantId);
        payment.setBillingPeriod(billingPeriod);
        payment.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        payment.setPaymentMethod(method);
        payment.setNotes(notes);
        payment.setPaidAt(paidAt);
        payment.setCreatedAt(paidAt);
        payment.setCreatedByUserId(adminUserId);
        feePaymentRepository.save(payment);
    }

    private Category ensureCategory(UUID storeId, String name, String slug) {
        return categoryRepository.findByStoreIdAndSlugIgnoreCase(storeId, slug)
                .orElseGet(() -> {
                    Category category = new Category();
                    category.setStoreId(storeId);
                    category.setName(name);
                    category.setSlug(slug);
                    category.setActive(true);
                    return categoryRepository.save(category);
                });
    }

    private UUID ensureMerchant(
            UUID storeId,
            String brandName,
            String skuPrefix,
            String publicBio,
            String coverImageUrl,
            String location,
            String instagramHandle,
            String contactPhone,
            BigDecimal commissionPercentage
    ) {
        return storeMerchantRepository.findByStoreIdAndSkuPrefixIgnoreCase(storeId, skuPrefix)
                .map(existing -> {
                    merchantRepository.findById(existing.getMerchantId()).ifPresent(merchant -> {
                        if (merchant.getContactPhone() == null || merchant.getContactPhone().isBlank()) {
                            merchant.setContactPhone(contactPhone);
                            merchantRepository.save(merchant);
                        }
                    });
                    return existing.getMerchantId();
                })
                .orElseGet(() -> {
                    Merchant merchant = new Merchant();
                    merchant.setDisplayName(brandName);
                    merchant.setPublicBio(publicBio);
                    merchant.setCoverImageUrl(coverImageUrl);
                    merchant.setLocation(location);
                    merchant.setInstagramHandle(instagramHandle);
                    merchant.setContactPhone(contactPhone);
                    merchant = merchantRepository.save(merchant);

                    StoreMerchant storeMerchant = new StoreMerchant();
                    storeMerchant.setStoreId(storeId);
                    storeMerchant.setMerchantId(merchant.getId());
                    storeMerchant.setSkuPrefix(skuPrefix);
                    storeMerchant.setCommissionPercentage(commissionPercentage);
                    storeMerchant.setMonthlyRentAmount(new BigDecimal("25000.00"));
                    storeMerchant.setFeeDueDay(10);
                    storeMerchant.setActive(true);
                    storeMerchantRepository.save(storeMerchant);

                    return merchant.getId();
                });
    }

    private Product ensureProduct(
            UUID storeId,
            UUID merchantId,
            UUID categoryId,
            String sku,
            String name,
            String description,
            BigDecimal unitPrice,
            int stockAvailable,
            String imageUrl
    ) {
        return productRepository.findByStoreIdAndSkuIgnoreCase(storeId, sku)
                .orElseGet(() -> {
                    Product product = new Product();
                    product.setStoreId(storeId);
                    product.setMerchantId(merchantId);
                    product.setCategoryId(categoryId);
                    product.setSku(sku);
                    product.setName(name);
                    product.setDescription(description);
                    product.setUnitPrice(unitPrice);
                    product.setInitialQuantity(Math.max(stockAvailable, 5));
                    product.setStockAvailable(stockAvailable);
                    product.setStockReserved(0);
                    product.setLowStockThreshold(2);
                    product.setChannelVisibility(ChannelVisibility.BOTH);
                    product.setImageUrl(imageUrl);
                    product.setImageStatus(imageUrl != null ? ImageStatus.APPROVED : ImageStatus.NONE);
                    product.setActive(true);
                    return productRepository.save(product);
                });
    }

    private void ensureShippingZone(
            UUID storeId,
            String name,
            String zipCodePatterns,
            BigDecimal price,
            int priority
    ) {
        List<ShippingZone> existing = shippingZoneRepository.findByStoreIdOrderByPriorityDescNameAsc(storeId);
        boolean alreadyExists = existing.stream().anyMatch(z -> z.getName().equalsIgnoreCase(name));
        if (alreadyExists) {
            return;
        }
        ShippingZone zone = new ShippingZone();
        zone.setStoreId(storeId);
        zone.setName(name);
        zone.setZipCodePatterns(zipCodePatterns);
        zone.setPrice(price);
        zone.setPriority(priority);
        zone.setActive(true);
        shippingZoneRepository.save(zone);
    }

    private record DemoLineSpec(String sku, int quantity) {
    }

    private record DemoOrderSpec(
            String orderNumber,
            OrderChannel channel,
            OrderStatus status,
            PaymentMethod paymentMethod,
            FulfillmentType fulfillmentType,
            String customerName,
            List<DemoLineSpec> lines,
            BigDecimal shippingAmount,
            String customerInstagram
    ) {
    }
}
