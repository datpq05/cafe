package com.artisan.cafe.repository;

import com.artisan.cafe.model.Customer;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByPhone(String phone);

    Optional<Customer> findByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Customer c WHERE c.phone = :phone")
    Optional<Customer> findByPhoneForUpdate(@Param("phone") String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Customer c WHERE c.id = :id")
    Optional<Customer> findForUpdate(@Param("id") long id);

    @Query("""
            SELECT c FROM Customer c
            WHERE :q = '' OR lower(c.fullName) LIKE lower(concat('%', :q, '%'))
               OR coalesce(c.phone, '') LIKE concat('%', :q, '%')
               OR lower(coalesce(c.email, '')) LIKE lower(concat('%', :q, '%'))
            ORDER BY c.id DESC
            """)
    List<Customer> search(@Param("q") String q);
}
