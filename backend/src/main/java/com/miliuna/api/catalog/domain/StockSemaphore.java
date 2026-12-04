package com.miliuna.api.catalog.domain;

public enum StockSemaphore {
    GREEN,
    YELLOW,
    RED;

    public static StockSemaphore calculate(int stockAvailable, int lowStockThreshold) {
        if (stockAvailable <= 0) {
            return RED;
        }
        if (stockAvailable <= lowStockThreshold) {
            return YELLOW;
        }
        return GREEN;
    }
}
