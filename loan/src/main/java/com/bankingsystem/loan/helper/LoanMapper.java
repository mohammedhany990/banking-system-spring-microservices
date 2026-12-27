package com.bankingsystem.loan.helper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.factory.Mappers;

import com.bankingsystem.loan.dto.LoanRepaymentDto;
import com.bankingsystem.loan.dto.CreateLoanRequest;
import com.bankingsystem.loan.dto.LoanDto;
import com.bankingsystem.loan.dto.RepaymentScheduleDto;
import com.bankingsystem.loan.dto.RepaymentStatus;
import com.bankingsystem.loan.entity.Loan;
import com.bankingsystem.loan.entity.LoanRepayment;

@Mapper(componentModel = "spring")
public interface LoanMapper {

    LoanMapper INSTANCE = Mappers.getMapper(LoanMapper.class);

    Loan loanRequestDtoToLoan(CreateLoanRequest dto);

    LoanDto loanToLoanDto(Loan loan);

    List<LoanDto> loansToLoanDtos(List<Loan> loans);
    
    LoanRepaymentDto loanRepaymentToLoanRepaymentDto(LoanRepayment entity);
    
    List<LoanRepaymentDto> loanRepaymentsToLoanRepaymentDtos(List<LoanRepayment> entities);


    LoanRepayment loanRepaymentDtoToLoanRepayment(LoanRepaymentDto dto);

    @Mapping(target = "repaymentId", source = "id")
    @Mapping(target = "amountDue", source = "amount")
    @Mapping(target = "status", expression = "java(mapRepaymentStatus(entity))")
    RepaymentScheduleDto loanRepaymentToRepaymentScheduleDto(LoanRepayment entity);

    List<RepaymentScheduleDto> loanRepaymentsToRepaymentScheduleDtos(List<LoanRepayment> entities);

    default RepaymentStatus mapRepaymentStatus(LoanRepayment entity) {
        if (Boolean.TRUE.equals(entity.getIsPaid())) {
            return RepaymentStatus.PAID;
        }
        if (entity.getDueDate() != null && entity.getDueDate().isBefore(java.time.LocalDate.now())) {
            return RepaymentStatus.OVERDUE;
        }
        return RepaymentStatus.PENDING;
    }

}