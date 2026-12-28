package com.bankingsystem.customer.service;

import com.bankingsystem.customer.client.NotificationClient;
import com.bankingsystem.customer.dto.CreateNotificationDto;
import com.bankingsystem.customer.dto.CustomerDto;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.exception.CustomerAlreadyExistsException;
import com.bankingsystem.customer.exception.DetailsChangeRequiresReviewException;
import com.bankingsystem.customer.exception.CustomerNotFoundException;
import com.bankingsystem.customer.helper.CallerIdentity;
import com.bankingsystem.customer.helper.CustomerMapper;
import com.bankingsystem.customer.repository.CustomerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;
    private final NotificationClient notificationClient;

    /**
     * Registration creates the customer before that customer can sign in, so this one is the
     * bank's own work. A customer cannot create customers.
     */
    public CustomerDto createCustomer(CustomerDto customerDto) {
        CallerIdentity.requireBankWork();

        if (customerRepository.existsByEmail(customerDto.getEmail())) {
            throw new CustomerAlreadyExistsException("Customer with this email already exists");
        }
        if (customerRepository.existsByUsername(customerDto.getUsername())) {
            throw new CustomerAlreadyExistsException("Customer with this username already exists");
        }
        Customer customer = customerMapper.toEntity(customerDto);

        customer.setActive(true);

        customer = customerRepository.saveAndFlush(customer);

        try {
            notificationClient.createNotification(
                    CreateNotificationDto
                            .builder()
                            .customerId(customer.getId())
                            .customerEmail(customer.getEmail())
                            .title("Welcome to Hany Bank")
                            .type("GENERAL")
                            .template("WELCOME")
                            .params(welcomeParams(customer))
                            .message("Hello " + customer.getFirstName()
                                    + ", your account has been successfully created. Enjoy our services!")
                            .build()
            );

            log.info("Notification sent successfully for customer id {}", customer.getId());
        } catch (Exception e) {
            log.error("Failed to send notification for customer id {}", customer.getId(), e);
        }

        return customerMapper.toDto(customer);
    }

    /** The facts the welcome message needs: the customer's name, when there is one. */
    private java.util.Map<String, String> welcomeParams(Customer customer) {
        java.util.Map<String, String> params = new java.util.HashMap<>();
        if (customer.getFirstName() != null) {
            params.put("name", customer.getFirstName());
        }
        return params;
    }

    public List<CustomerDto> getAllCustomers() {
        CallerIdentity.requireBankWork();

        List<Customer> customers = customerRepository.findAll();

        return customers
                .stream()
                .map(customerMapper::toDto)
                .toList();
    }

    public CustomerDto getCustomerById(Long id) {
        return getCustomerById(id, false);
    }

    /**
     * @param bankWork the caller presented the bank's own credential, so the record is read for the
     *                 bank's work rather than for the customer it belongs to, as when a transfer
     *                 has to tell the receiving customer their money arrived.
     */
    public CustomerDto getCustomerById(Long id, boolean bankWork) {
        if (!bankWork) {
            CallerIdentity.requireSelfOrBankWork(id);
        }

        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer not found with id: " + id));
        return customerMapper.toDto(customer);
    }

    public void deleteCustomer(Long id) {
        CallerIdentity.requireBankWork();

        if (!customerRepository.existsById(id)) {
            throw new CustomerNotFoundException("Customer not found with id: " + id);
        }
        customerRepository.deleteById(id);
    }

    /**
     * Changes the customer that is already there. Building a new one from the old one left the id
     * behind, so the save inserted a second row and the unique email or username stopped it.
     */
    @Transactional
    public CustomerDto updateCustomer(Long id, CustomerDto customerDto) {
        CallerIdentity.requireSelfOrBankWork(id);

        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer not found with id: " + id));

        if (!CallerIdentity.isService() && !CallerIdentity.isAdmin()) {
            boolean identityChanged = !Objects.equals(customer.getEmail(), customerDto.getEmail())
                    || !Objects.equals(customer.getPhone(), customerDto.getPhone())
                    || !Objects.equals(customer.getAddress(), customerDto.getAddress())
                    || !Objects.equals(customer.getUsername(), customerDto.getUsername());
            if (identityChanged) {
                throw new DetailsChangeRequiresReviewException();
            }
        }

        if (!customer.getEmail().equals(customerDto.getEmail())
                && customerRepository.existsByEmail(customerDto.getEmail())) {
            throw new CustomerAlreadyExistsException("Customer with this email already exists");
        }
        if (!customer.getUsername().equals(customerDto.getUsername())
                && customerRepository.existsByUsername(customerDto.getUsername())) {
            throw new CustomerAlreadyExistsException("Customer with this username already exists");
        }

        customer.setFirstName(customerDto.getFirstName());
        customer.setLastName(customerDto.getLastName());
        customer.setUsername(customerDto.getUsername());
        customer.setEmail(customerDto.getEmail());
        customer.setPhone(customerDto.getPhone());
        customer.setAddress(customerDto.getAddress());
        // A customer editing their details is not stating a language they did not touch.
        if (customerDto.getPreferredLanguage() != null && !customerDto.getPreferredLanguage().isBlank()) {
            customer.setPreferredLanguage(com.bankingsystem.customer.helper.CustomerMapper
                    .language(customerDto.getPreferredLanguage()));
        }
        // Whether the customer may use the bank is the bank's decision, not a field a customer
        // sends back about themselves.
        if (CallerIdentity.isService() || CallerIdentity.isAdmin()) {
            customer.setActive(customerDto.isActive());
        }

        Customer savedCustomer = customerRepository.save(customer);

        return customerMapper.toDto(savedCustomer);
    }

    /**
     * The language the bank writes to this customer in. The customer changes their own, and the
     * user service sets it at registration; the bank may change anyone's.
     */
    @Transactional
    public CustomerDto updateLanguage(Long id, String language) {
        CallerIdentity.requireSelfOrBankWork(id);

        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer not found with id: " + id));
        customer.setPreferredLanguage(com.bankingsystem.customer.helper.CustomerMapper.language(language));
        return customerMapper.toDto(customerRepository.save(customer));
    }

    public CustomerDto getCustomerByUsername(String username) {
        CallerIdentity.requireBankWork();

        Customer customer = customerRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("Customer not found with username: " + username));
        return customerMapper.toDto(customer);
    }

}
