package com.miliuna.api.common.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(StoreWebPausedException.class)
    public ProblemDetail handleStoreWebPaused(StoreWebPausedException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.LOCKED,
                "Tienda online pausada temporalmente",
                ex.getMessage(),
                "STORE_WEB_PAUSED",
                request
        );
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.NOT_FOUND,
                "Recurso no encontrado",
                ex.getMessage(),
                "RESOURCE_NOT_FOUND",
                request
        );
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ProblemDetail handleNoResourceFound(NoResourceFoundException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.NOT_FOUND,
                "Recurso no encontrado",
                "El recurso solicitado no existe.",
                "RESOURCE_NOT_FOUND",
                request
        );
    }

    @ExceptionHandler(BusinessConflictException.class)
    public ProblemDetail handleBusinessConflict(BusinessConflictException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.CONFLICT,
                "Conflicto de negocio",
                ex.getMessage(),
                "BUSINESS_CONFLICT",
                request
        );
    }

    @ExceptionHandler(PaymentGatewayException.class)
    public ProblemDetail handlePaymentGatewayException(PaymentGatewayException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.BAD_GATEWAY,
                "Error de comunicación con la pasarela de pagos",
                ex.getMessage(),
                "PAYMENT_GATEWAY_ERROR",
                request
        );
    }

    @ExceptionHandler(MediaStorageNotConfiguredException.class)
    public ProblemDetail handleMediaStorageNotConfigured(MediaStorageNotConfiguredException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Servicio de imágenes no disponible",
                ex.getMessage(),
                "MEDIA_STORAGE_NOT_CONFIGURED",
                request
        );
    }

    @ExceptionHandler(WebhookAuthenticationException.class)
    public ProblemDetail handleWebhookAuthenticationException(WebhookAuthenticationException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.UNAUTHORIZED,
                "Firma de webhook inválida",
                ex.getMessage(),
                "INVALID_WEBHOOK_SIGNATURE",
                request
        );
    }

    @ExceptionHandler(CsvValidationException.class)
    public ProblemDetail handleCsvValidation(CsvValidationException ex, HttpServletRequest request) {
        ProblemDetail problem = buildProblemDetail(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Errores de validación en el archivo CSV",
                ex.getMessage(),
                "CSV_VALIDATION_ERROR",
                request
        );
        problem.setProperty("rowErrors", ex.getRowErrors());
        return problem;
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLocking(ObjectOptimisticLockingFailureException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.CONFLICT,
                "Conflicto de concurrencia",
                "El recurso fue modificado simultáneamente por otra operación. Por favor, recargá e intentá nuevamente.",
                "CONCURRENCY_CONFLICT",
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.CONFLICT,
                "Conflicto de integridad de datos",
                "La operación viola una restricción de integridad en la base de datos.",
                "DATA_INTEGRITY_VIOLATION",
                request
        );
    }

    @ExceptionHandler({BadCredentialsException.class, AuthenticationException.class})
    public ProblemDetail handleAuthenticationException(AuthenticationException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.UNAUTHORIZED,
                "No autorizado",
                "Credenciales inválidas",
                "INVALID_CREDENTIALS",
                request
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.FORBIDDEN,
                "Acceso denegado",
                "No tenés permisos suficientes para realizar esta operación.",
                "ACCESS_DENIED",
                request
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        ProblemDetail problem = buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Datos de entrada inválidos",
                "Uno o más campos contienen errores de validación.",
                "VALIDATION_ERROR",
                request
        );
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        problem.setProperty("errors", fieldErrors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleNotReadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Formato de solicitud inválido",
                "El cuerpo de la solicitud no pudo ser procesado o contiene valores inválidos.",
                "MALFORMED_REQUEST",
                request
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Datos de entrada inválidos",
                ex.getMessage(),
                "VALIDATION_ERROR",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGenericException(Exception ex, HttpServletRequest request) {
        return buildProblemDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Error interno del servidor",
                "Ocurrió un error inesperado al procesar la solicitud.",
                "INTERNAL_ERROR",
                request
        );
    }

    private ProblemDetail buildProblemDetail(
            HttpStatus status,
            String title,
            String detail,
            String errorCode,
            HttpServletRequest request
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        if (request != null && request.getRequestURI() != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        problem.setProperty("errorCode", errorCode);
        problem.setProperty("timestamp", Instant.now());
        return problem;
    }
}
