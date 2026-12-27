package com.bankingsystem.customer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.bankingsystem.customer.service.RequestReference;

class RequestReferenceTest {

    @Test
    void aReferenceCarriesTheKindTheYearAndThePaddedId() {
        assertEquals("CB-" + LocalDate.now().getYear() + "-000012", RequestReference.format("cb", 12L));
    }

    @Test
    void theIdKeepsItsLeadingZeros() {
        assertEquals("TKT-" + LocalDate.now().getYear() + "-000001", RequestReference.format("TKT", 1L));
    }
}
