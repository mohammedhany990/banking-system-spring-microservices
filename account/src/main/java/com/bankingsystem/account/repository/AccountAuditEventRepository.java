package com.bankingsystem.account.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.bankingsystem.account.entity.AccountAuditEvent;

@Repository
public interface AccountAuditEventRepository
        extends JpaRepository<AccountAuditEvent, Long>, JpaSpecificationExecutor<AccountAuditEvent> {
}
