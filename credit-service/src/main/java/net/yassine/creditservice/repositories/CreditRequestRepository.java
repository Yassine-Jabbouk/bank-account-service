package net.yassine.creditservice.repositories;

import net.yassine.creditservice.entities.CreditRequest;
import net.yassine.creditservice.entities.CreditStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {
    Optional<CreditRequest> findByReference(String reference);

    List<CreditRequest> findByClientIdOrderByCreatedAtDesc(String clientId);

    @Query("""
            select c from CreditRequest c
            where c.createdAt >= :from and c.createdAt < :to
              and (:status is null or c.status = :status)
            order by c.createdAt desc
            """)
    List<CreditRequest> search(@Param("from") Instant from, @Param("to") Instant to, @Param("status") CreditStatus status);

    @Query("select c from CreditRequest c where c.createdAt >= :from and c.createdAt < :to")
    List<CreditRequest> findSubmittedBetween(@Param("from") Instant from, @Param("to") Instant to);
}
