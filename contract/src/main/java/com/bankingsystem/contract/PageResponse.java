package com.bankingsystem.contract;

import java.util.List;

/**
 * One page of a list, in a shape Jackson can write.
 *
 * Spring's own Page carries a Sort inside it, and writing that to JSON throws
 * ("Couldn't serialize object transactionDate: DESC"), so every paged endpoint answers with this
 * instead. The field names are the ones Spring's Page JSON used, so a client that already reads
 * content, number and totalPages needs no change.
 */
public record PageResponse<T>(List<T> content, int number, int size, long totalElements, int totalPages) {
}
