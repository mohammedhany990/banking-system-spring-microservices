package com.bankingsystem.customer.admin;

import java.time.Instant;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankingsystem.customer.dto.CustomerDto;
import com.bankingsystem.customer.dto.CustomerStatusRequest;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.entity.CustomerStatus;
import com.bankingsystem.customer.exception.CustomerNotFoundException;
import com.bankingsystem.customer.exception.InvalidCustomerOperationException;
import com.bankingsystem.customer.helper.CustomerMapper;
import com.bankingsystem.customer.repository.CustomerRepository;
import com.bankingsystem.security.AuthenticatedCaller;

import lombok.RequiredArgsConstructor;

/**
 * The customer half of the admin area: find a customer, open their file, and freeze, suspend or
 * reactivate them. Every method starts by refusing a caller whose verified token is not an
 * administrator.
 */
@Service
@RequiredArgsConstructor
public class AdminCustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;

    @Transactional(readOnly = true)
    public Page<CustomerDto> search(String search, int page, int size) {
        AdminCaller.require();
        String term = "%" + (search == null || search.isBlank() ? "" : search.trim().toLowerCase()) + "%";
        return customerRepository
                .search(term, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                .map(customerMapper::toDto);
    }

    @Transactional(readOnly = true)
    public CustomerDto find(Long customerId) {
        AdminCaller.require();
        return customerMapper.toDto(load(customerId));
    }

    @Transactional
    public CustomerDto setStatus(Long customerId, CustomerStatusRequest request) {
        AuthenticatedCaller caller = AdminCaller.require();
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw new InvalidCustomerOperationException("A reason is required");
        }
        Customer customer = load(customerId);
        CustomerStatus status = request.getStatus();
        customer.setStatus(status);
        customer.setStatusReason(request.getReason().trim());
        customer.setStatusChangedBy(caller.username());
        customer.setStatusChangedAt(Instant.now());
        customer.setActive(status != CustomerStatus.SUSPENDED);
        return customerMapper.toDto(customerRepository.save(customer));
    }

    private Customer load(Long customerId) {
        return customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException("No customer with id " + customerId));
    }
}
