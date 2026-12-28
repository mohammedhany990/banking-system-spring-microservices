package com.bankingsystem.user.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);

    Optional<User> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCaseForUpdate(@Param("email") String email);

    /** The admin customer search: one term, matched against the three fields a person knows. */
    @Query("select u from User u where lower(u.username) like :term or lower(u.email) like :term or lower(u.fullName) like :term order by u.id")
    Page<User> search(@Param("term") String term, Pageable pageable);

    Optional<User> findByCustomerId(Long customerId);

    List<User> findByRole(Role role);

    @Query("select u from User u where u.totpSecret is not null")
    List<User> findWithTotpSecret();

    boolean existsByUsername(String username);
    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);
    boolean existsByRole(Role role);
}
