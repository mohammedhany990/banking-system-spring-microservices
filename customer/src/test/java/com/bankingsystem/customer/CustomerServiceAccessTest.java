package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.bankingsystem.customer.client.NotificationClient;
import com.bankingsystem.customer.dto.CustomerDto;
import com.bankingsystem.customer.entity.Customer;
import com.bankingsystem.customer.exception.DetailsChangeRequiresReviewException;
import com.bankingsystem.customer.exception.ForbiddenRequestException;
import com.bankingsystem.customer.helper.CustomerMapper;
import com.bankingsystem.customer.repository.CustomerRepository;
import com.bankingsystem.customer.service.CustomerService;
import com.bankingsystem.security.AuthenticatedCaller;
import com.bankingsystem.security.CallerContext;
import com.bankingsystem.security.InternalCall;

/**
 * The customer records are the bank's, not a customer's: registration and sign-in read them
 * before the person has a token, and staff manage them. A customer sees their own record only.
 */
@ExtendWith(MockitoExtension.class)
class CustomerServiceAccessTest {

    private static final Long CUSTOMER = 7L;
    private static final Long SOMEONE_ELSE = 8L;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerMapper customerMapper;

    @Mock
    private NotificationClient notificationClient;

    private CustomerService service;

    @BeforeEach
    void setUp() {
        service = new CustomerService(customerRepository, customerMapper, notificationClient);
    }

    @AfterEach
    void tearDown() {
        CallerContext.clear();
    }

    private void signedInAsCustomer() {
        CallerContext.set(new AuthenticatedCaller("journey", 1L, CUSTOMER, "CUSTOMER"));
    }

    private void signedInAsTheBank() {
        CallerContext.set(new AuthenticatedCaller("service", null, null, InternalCall.ROLE));
    }

    private Customer customer(Long id) {
        return Customer.builder()
                .id(id)
                .firstName("Journey")
                .lastName("Customer")
                .username("journey")
                .email("journey@example.com")
                .active(true)
                .build();
    }

    private CustomerDto dto(String email) {
        return CustomerDto.builder()
                .firstName("Journey")
                .lastName("Customer")
                .username("journey")
                .email(email)
                .active(true)
                .build();
    }

    @Test
    void aCustomerCannotReadSomeoneElsesRecord() {
        signedInAsCustomer();
        assertThrows(ForbiddenRequestException.class, () -> service.getCustomerById(SOMEONE_ELSE, false));
    }

    @Test
    void aCustomerCanReadTheirOwnRecord() {
        signedInAsCustomer();
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(customer(CUSTOMER)));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        assertEquals("journey@example.com", service.getCustomerById(CUSTOMER, false).getEmail());
    }

    @Test
    void theBankReadsAnyRecordSoRegistrationAndCardIssueWork() {
        signedInAsTheBank();
        when(customerRepository.findById(SOMEONE_ELSE)).thenReturn(Optional.of(customer(SOMEONE_ELSE)));
        when(customerMapper.toDto(any())).thenReturn(dto("someone@example.com"));

        assertEquals("someone@example.com", service.getCustomerById(SOMEONE_ELSE, false).getEmail());
    }

    @Test
    void aCustomerCannotListCreateOrDeleteCustomers() {
        signedInAsCustomer();
        assertThrows(ForbiddenRequestException.class, () -> service.getAllCustomers());
        assertThrows(ForbiddenRequestException.class, () -> service.createCustomer(dto("new@example.com")));
        assertThrows(ForbiddenRequestException.class, () -> service.deleteCustomer(SOMEONE_ELSE));
        assertThrows(ForbiddenRequestException.class,
                () -> service.updateCustomer(SOMEONE_ELSE, dto("journey@example.com")));
    }

    @Test
    void theBankCanListCustomers() {
        signedInAsTheBank();
        when(customerRepository.findAll()).thenReturn(List.of(customer(CUSTOMER)));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        assertEquals(1, service.getAllCustomers().size());
    }

    @Test
    void anUpdateChangesTheCustomerItFoundInsteadOfAddingANewOne() {
        signedInAsTheBank();
        Customer existing = customer(CUSTOMER);
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        service.updateCustomer(CUSTOMER, dto("journey@example.com"));

        verify(customerRepository).save(org.mockito.ArgumentMatchers.argThat(saved -> CUSTOMER.equals(saved.getId())
                && saved == existing));
        assertEquals("journey@example.com", existing.getEmail());
    }

    @Test
    void aCustomerCannotWriteTheFieldsTheReviewFlowExistsFor() {
        signedInAsCustomer();
        Customer existing = customer(CUSTOMER);
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));

        CustomerDto sent = dto("somewhere-else@example.com");
        assertThrows(DetailsChangeRequiresReviewException.class, () -> service.updateCustomer(CUSTOMER, sent));
        assertEquals("journey@example.com", existing.getEmail());
        verify(customerRepository, never()).save(any());
    }

    @Test
    void aCustomerCannotWriteTheirOwnSignInNameEither() {
        signedInAsCustomer();
        Customer existing = customer(CUSTOMER);
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));

        CustomerDto sent = dto("journey@example.com");
        sent.setUsername("someone-else");
        assertThrows(DetailsChangeRequiresReviewException.class, () -> service.updateCustomer(CUSTOMER, sent));
    }

    @Test
    void aCustomerCanStillCorrectTheirOwnName() {
        signedInAsCustomer();
        Customer existing = customer(CUSTOMER);
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        CustomerDto sent = dto("journey@example.com");
        sent.setFirstName("Renamed");
        service.updateCustomer(CUSTOMER, sent);

        assertEquals("Renamed", existing.getFirstName());
    }

    @Test
    void theApprovedChangeStillWritesTheRecordBecauseItIsTheBankThatWritesIt() {
        signedInAsTheBank();
        Customer existing = customer(CUSTOMER);
        existing.setAddress("Old address");
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        CustomerDto sent = dto("journey@example.com");
        sent.setAddress("New address");
        service.updateCustomer(CUSTOMER, sent);

        assertEquals("New address", existing.getAddress());
    }

    @Test
    void aCustomerCannotSwitchTheirOwnAccountBackOn() {
        signedInAsCustomer();
        Customer existing = customer(CUSTOMER);
        existing.setActive(false);
        when(customerRepository.findById(CUSTOMER)).thenReturn(Optional.of(existing));
        when(customerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(customerMapper.toDto(any())).thenReturn(dto("journey@example.com"));

        CustomerDto sent = dto("journey@example.com");
        sent.setActive(true);
        service.updateCustomer(CUSTOMER, sent);

        assertFalse(existing.isActive(), "the bank decides whether a customer may use the bank");
    }
}
