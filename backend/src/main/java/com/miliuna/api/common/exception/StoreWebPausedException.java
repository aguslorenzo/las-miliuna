package com.miliuna.api.common.exception;

public class StoreWebPausedException extends RuntimeException {

    public StoreWebPausedException(String message) {
        super(message);
    }

    public StoreWebPausedException() {
        super("La tienda online se encuentra pausada temporalmente mientras atendemos en el local físico.");
    }
}
