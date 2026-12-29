package com.bankingsystem.transaction.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bankingsystem.transaction.entity.LedgerAccountKind;
import com.bankingsystem.transaction.entity.LedgerPosting;
import com.bankingsystem.transaction.entity.LedgerSide;
import com.bankingsystem.transaction.entity.TreasuryAccount;

public interface LedgerPostingRepository extends JpaRepository<LedgerPosting, Long> {

    List<LedgerPosting> findByEntryId(Long entryId);

    List<LedgerPosting> findByBankAccountId(Long bankAccountId);

    @Query("""
            select coalesce(sum(p.amount), 0) from LedgerPosting p
            where p.entryId = :entryId and p.side = :side
            """)
    BigDecimal totalForEntry(@Param("entryId") Long entryId, @Param("side") LedgerSide side);

    @Query("""
            select coalesce(sum(p.amount), 0) from LedgerPosting p
            where p.bankAccountId = :accountId and p.accountKind = :kind and p.side = :side
            """)
    BigDecimal totalForAccount(@Param("accountId") Long accountId,
            @Param("kind") LedgerAccountKind kind, @Param("side") LedgerSide side);

    @Query("""
            select coalesce(sum(p.amount), 0) from LedgerPosting p
            where p.treasuryAccount = :account and p.side = :side
            """)
    BigDecimal totalForTreasury(@Param("account") TreasuryAccount account, @Param("side") LedgerSide side);

    @Query("""
            select p.treasuryAccount, p.side, sum(p.amount) from LedgerPosting p
            where p.accountKind = com.bankingsystem.transaction.entity.LedgerAccountKind.TREASURY
            group by p.treasuryAccount, p.side
            """)
    List<Object[]> treasuryTotals();

    @Query("""
            select coalesce(sum(case when p.side = com.bankingsystem.transaction.entity.LedgerSide.CREDIT
                                     then p.amount else -p.amount end), 0)
            from LedgerPosting p
            where p.accountKind = com.bankingsystem.transaction.entity.LedgerAccountKind.CUSTOMER
            """)
    BigDecimal customerLiability();

    long countByEntryId(Long entryId);
}
