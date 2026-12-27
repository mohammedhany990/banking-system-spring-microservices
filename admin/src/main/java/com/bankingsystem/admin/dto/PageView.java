package com.bankingsystem.admin.dto;

import java.util.List;

/** One page of anything, in the shape Spring Data answers with. */
public record PageView<T>(List<T> content, long totalElements, int totalPages, int number, int size) {
}
