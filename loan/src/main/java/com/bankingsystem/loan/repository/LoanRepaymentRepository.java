package com.bankingsystem.loan.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.bankingsystem.loan.entity.LoanRepayment;

@Repository
public interface LoanRepaymentRepository extends JpaRepository<LoanRepayment, Long> {

    List<LoanRepayment> findByLoanIdOrderByDueDateAsc(Long loanId);

    List<LoanRepayment> findByLoanIdInOrderByDueDateAsc(Collection<Long> loanIds);
}
