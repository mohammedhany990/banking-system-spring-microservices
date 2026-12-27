package com.bankingsystem.user.config;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.bankingsystem.contract.ApiFailure;
import com.bankingsystem.contract.ApiResponse;
import com.bankingsystem.contract.FieldFailure;

import io.micrometer.core.instrument.MeterRegistry;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The only place this service turns a failure into a response. Every failure a person can
 * cause is an ApiFailure subclass carrying its own status and code; this handles those, then
 * the framework's own refusals, then anything unexpected as a bare 500 with no internal detail
 * in the body.
 */
@RestControllerAdvice
@Slf4j
@RequiredArgsConstructor
public class UserFailureAdvice {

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

    @ExceptionHandler({ BadCredentialsException.class, UsernameNotFoundException.class })
    public ResponseEntity<ApiResponse<Void>> onBadCredentials(Exception exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.failed("INVALID_CREDENTIALS", "Wrong username or password"));
    }

    @ExceptionHandler({ org.springframework.security.authentication.DisabledException.class,
            org.springframework.security.authentication.LockedException.class })
    public ResponseEntity<ApiResponse<Void>> onSuspendedAccount(Exception exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.failed("ACCOUNT_SUSPENDED",
                        "This account is suspended. Contact the bank."));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> onWrongMethod(HttpRequestMethodNotSupportedException exception) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ApiResponse.failed("METHOD_NOT_ALLOWED", "That method is not allowed on this address"));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> onMissingParameter(MissingServletRequestParameterException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.failed("PARAMETER_MISSING",
                        "The parameter " + exception.getParameterName() + " is required"));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> onMistypedParameter(MethodArgumentTypeMismatchException exception) {
        return ResponseEntity.badRequest()
                .body(ApiResponse.failed("PARAMETER_INVALID",
                        "The value of " + exception.getName() + " is not valid"));
    }

    @ExceptionHandler({ NoHandlerFoundException.class, NoResourceFoundException.class })
    public ResponseEntity<ApiResponse<Void>> onUnknownAddress(Exception exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiResponse.failed("ENDPOINT_NOT_FOUND", "There is nothing at this address"));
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
