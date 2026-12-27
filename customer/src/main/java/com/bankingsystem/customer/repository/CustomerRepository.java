package com.bankingsystem.customer.repository;

import com.bankingsystem.customer.entity.Customer;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<Customer, Long> {
    boolean existsByEmail(String email);
    boolean existsByUsername(String username);
    Optional<Customer> findByEmail(String email);
    Optional<Customer> findByUsername(String username);

    /** The admin customer search: one term, matched against the fields a person knows. */
    @Query("select c from Customer c where lower(c.username) like :term or lower(c.email) like :term "
            + "or lower(c.firstName) like :term or lower(c.lastName) like :term order by c.id")
    Page<Customer> search(@Param("term") String term, Pageable pageable);
}
