package com.bankingsystem.admin.config;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.FieldFailure;

import feign.FeignException;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The only place this service turns a failure into a response. A service it depends on being
 * unavailable is reported as such rather than as an empty screen, because an admin who sees no
 * pending requests must be able to trust that there are none.
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class AdminFailureAdvice {

    private final MeterRegistry meters;

    @ExceptionHandler(ApiFailure.class)
    public ResponseEntity<ApiResponse<Void>> onApiFailure(ApiFailure failure) {
        meters.counter("bank.api.failures", "code", failure.getCode()).increment();
        return ResponseEntity.status(failure.getStatus())
                .body(ApiResponse.failed(failure.getCode(), failure.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> onInvalidBody(MethodArgumentNotValidException exception) {
        List<FieldFailure> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldFailure(error.getField(), "FIELD_INVALID", error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest()
                .body(ApiResponse.failed("VALIDATION_FAILED", "Some fields are invalid", errors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> onUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.failed("MALFORMED_REQUEST", "The request body could not be read"));
    }

    @ExceptionHandler(FeignException.Forbidden.class)
    public ResponseEntity<ApiResponse<Void>> onForbidden(FeignException.Forbidden exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.failed("FORBIDDEN", "That action was refused"));
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<ApiResponse<Void>> onServiceFailure(FeignException exception) {
        log.error("A service the admin area depends on failed", exception);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(ApiResponse.failed("SERVICE_UNAVAILABLE",
                        "One of the bank's services did not answer. Try again in a moment."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> onInvalidArgument(IllegalArgumentException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.failed("REQUEST_INVALID", exception.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> onUnexpected(Exception exception) {
        log.error("Unhandled failure", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.failed("INTERNAL_ERROR", "Something went wrong"));
    }
}
