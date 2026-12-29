package com.bankingsystem.transaction.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.transaction.dto.TreasuryPosition;
import com.bankingsystem.transaction.entity.LedgerAccountKind;
import com.bankingsystem.transaction.entity.LedgerEntry;
import com.bankingsystem.transaction.entity.LedgerEntryKind;
import com.bankingsystem.transaction.entity.LedgerLeg;
import com.bankingsystem.transaction.entity.LedgerPosting;
import com.bankingsystem.transaction.entity.LedgerSide;
import com.bankingsystem.transaction.entity.TreasuryAccount;
import com.bankingsystem.transaction.exception.InvalidTransactionException;
import com.bankingsystem.transaction.repository.LedgerEntryRepository;
import com.bankingsystem.transaction.repository.LedgerPostingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LedgerService {

    private final LedgerEntryRepository ledgerEntryRepository;
    private final LedgerPostingRepository ledgerPostingRepository;

    @Transactional
    public LedgerEntry post(LedgerEntryKind kind, Long transactionId, String operator, String reason,
            LedgerLeg debit, LedgerLeg credit) {
        if (kind == null || debit == null || credit == null) {
            throw new InvalidTransactionException("A posting needs a kind, a debit and a credit");
        }
        if (debit.amount() == null || credit.amount() == null
                || debit.amount().compareTo(BigDecimal.ZERO) <= 0
                || credit.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidTransactionException("A posting leg carries a positive amount");
        }
        if (debit.amount().compareTo(credit.amount()) != 0) {
            throw new InvalidTransactionException("The two sides of a posting must carry the same amount");
        }
        if (debit.kind() == LedgerAccountKind.TREASURY && credit.kind() == LedgerAccountKind.TREASURY) {
            throw new InvalidTransactionException("A posting moves money between the bank and an account");
        }
        requireLeg(debit);
        requireLeg(credit);

        LedgerEntry entry = ledgerEntryRepository.save(LedgerEntry.builder()
                .entryNumber(newEntryNumber())
                .entryDate(LocalDateTime.now())
                .kind(kind)
                .transactionId(transactionId)
                .operatorUsername(operator)
                .reason(reason)
                .build());
        ledgerPostingRepository.save(posting(entry.getId(), LedgerSide.DEBIT, debit));
        ledgerPostingRepository.save(posting(entry.getId(), LedgerSide.CREDIT, credit));
        return entry;
    }

    @Transactional(readOnly = true)
    public List<TreasuryPosition> treasuryPositions() {
        Map<TreasuryAccount, BigDecimal[]> totals = new EnumMap<>(TreasuryAccount.class);
        for (TreasuryAccount account : TreasuryAccount.values()) {
            totals.put(account, new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO });
        }
        for (Object[] row : ledgerPostingRepository.treasuryTotals()) {
            TreasuryAccount account = (TreasuryAccount) row[0];
            LedgerSide side = (LedgerSide) row[1];
            BigDecimal amount = (BigDecimal) row[2];
            BigDecimal[] sides = totals.get(account);
            if (sides == null) {
                continue;
            }
            if (side == LedgerSide.DEBIT) {
                sides[0] = sides[0].add(amount);
            } else {
                sides[1] = sides[1].add(amount);
            }
        }
        List<TreasuryPosition> positions = new ArrayList<>();
        for (TreasuryAccount account : TreasuryAccount.values()) {
            BigDecimal[] sides = totals.get(account);
            positions.add(new TreasuryPosition(account.name(), account.code(), sides[0], sides[1],
                    sides[0].subtract(sides[1])));
        }
        return positions;
    }

    @Transactional(readOnly = true)
    public BigDecimal customerLiability() {
        return ledgerPostingRepository.customerLiability();
    }

    @Transactional(readOnly = true)
    public List<LedgerPosting> postingsOf(Long entryId) {
        return ledgerPostingRepository.findByEntryId(entryId);
    }

    @Transactional(readOnly = true)
    public BigDecimal customerNet(Long bankAccountId) {
        BigDecimal credits = ledgerPostingRepository.totalForAccount(bankAccountId,
                LedgerAccountKind.CUSTOMER, LedgerSide.CREDIT);
        BigDecimal debits = ledgerPostingRepository.totalForAccount(bankAccountId,
                LedgerAccountKind.CUSTOMER, LedgerSide.DEBIT);
        return credits.subtract(debits);
    }

    private void requireLeg(LedgerLeg leg) {
        if (leg.kind() == LedgerAccountKind.TREASURY && leg.treasury() == null) {
            throw new InvalidTransactionException("A treasury leg names its treasury account");
        }
        if (leg.kind() == LedgerAccountKind.CUSTOMER && leg.bankAccountId() == null) {
            throw new InvalidTransactionException("A customer leg names its account");
        }
    }

    private LedgerPosting posting(Long entryId, LedgerSide side, LedgerLeg leg) {
        return LedgerPosting.builder()
                .entryId(entryId)
                .side(side)
                .accountKind(leg.kind())
                .treasuryAccount(leg.treasury())
                .bankAccountId(leg.bankAccountId())
                .amount(leg.amount())
                .postedAt(LocalDateTime.now())
                .build();
    }

    private String newEntryNumber() {
        return "LE-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }
}
