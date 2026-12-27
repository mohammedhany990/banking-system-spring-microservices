package com.bankingsystem.contract;

/**
 * One field that failed validation, so the client can put the message under the right input
 * without parsing English text.
 */
public record FieldFailure(String field, String code, String message) {
}
