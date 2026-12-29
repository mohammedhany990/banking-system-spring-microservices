package com.bankingsystem.transaction.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionResponse {
    
    private String transactionId;  // Unique transaction reference
    private Long accountId;        // Primary account involved
    private Long relatedAccountId; // For transfers (nullable)
    
    private BigDecimal amount;
    private BigDecimal balanceAfterTransaction;  // New balance after operation
    
    private String transactionType;             // Enum as String (DEPOSIT, WITHDRAWAL, TRANSFER)

    private String direction;                   // OUT or IN for the account on this row
    
    private String transactionStatus;            // Enum as String (PENDING, COMPLETED, REJECTED, REVERSED)
    
    private LocalDateTime transactionDate;
        
    private String referenceNumber;             // Bank reference number

    private String source;                      // Where a deposit's money came from

    private String sourceReference;             // The operator's own reference for that money

    private String operator;                    // Who posted it, when a person did

    private String reversalOf;                  // The deposit this row reverses

    private String reversalReason;

    private String ledgerEntry;                 // The double entry this row posted
    
    // Additional metadata
    private String customerName;                // For client display
    
    private String accountNumber;               // Masked for security
    
    // Standardized response fields
    private boolean success;
    
    private String message;                     // "Deposit successful", "Insufficient funds", etc.
    
    // Error details (if applicable)
    private String errorCode;
    
    private String errorDetails;
}