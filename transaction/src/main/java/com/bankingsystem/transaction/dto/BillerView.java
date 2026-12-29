package com.bankingsystem.transaction.dto;

/**
 * One biller the bank pays, with the bank's own name for it in each language it speaks.
 *
 * <p>The name lives here and nowhere else: the screen prints the one for the language it is showing,
 * and the sentence on the ledger is written from the same row. Two copies of these four names is how
 * one of them ends up out of date.
 */
public record BillerView(String code, String name, String nameAr) {
}
