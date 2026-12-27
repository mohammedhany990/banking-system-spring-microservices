package com.bankingsystem.contract;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The one shape every endpoint answers with, in this project and in the ride-hailing one.
 *
 * success  whether the call worked
 * code     a stable identifier the client maps to localized text, never shown to a person
 * message  an English fallback for logs and for clients that have no mapping
 * data     the payload, or null
 * errors   null unless the request failed validation, then one entry per field
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ApiResponse<T> {

    private boolean success;

    @Builder.Default
    private String code = "OK";

    private String message;

    private T data;

    private List<FieldFailure> errors;

    public static <T> ApiResponse<T> ok(T data) {
        return ApiResponse.<T>builder().success(true).data(data).build();
    }

    public static <T> ApiResponse<T> ok() {
        return ApiResponse.<T>builder().success(true).build();
    }

    public static <T> ApiResponse<T> failed(String code, String message) {
        return ApiResponse.<T>builder().success(false).code(code).message(message).build();
    }

    public static <T> ApiResponse<T> failed(String code, String message, List<FieldFailure> errors) {
        return ApiResponse.<T>builder().success(false).code(code).message(message).errors(errors).build();
    }
}
