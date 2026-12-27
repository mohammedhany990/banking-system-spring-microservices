package com.bankingsystem.loan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.bankingsystem.loan.dto.RepaymentScheduleDto;
import com.bankingsystem.loan.dto.RepaymentStatus;
import com.bankingsystem.loan.entity.LoanRepayment;
import com.bankingsystem.loan.helper.LoanMapper;

class LoanMapperTest {

    @Test
    void aPaidInstallmentReadsAsPaid() {
        LoanRepayment paid = LoanRepayment.builder()
                .id(7L)
                .loanId(1L)
                .dueDate(LocalDate.of(2027, 2, 28))
                .amount(new BigDecimal("467.37"))
                .isPaid(true)
                .amountPaid(new BigDecimal("467.37"))
                .paymentDate(LocalDate.of(2026, 12, 28))
                .build();

        RepaymentScheduleDto dto = LoanMapper.INSTANCE.loanRepaymentToRepaymentScheduleDto(paid);

        assertEquals(RepaymentStatus.PAID, dto.getStatus());
        assertEquals(LocalDate.of(2026, 12, 28), dto.getPaidOn());
        assertEquals(0, new BigDecimal("467.37").compareTo(dto.getAmountPaid()));
    }
}
