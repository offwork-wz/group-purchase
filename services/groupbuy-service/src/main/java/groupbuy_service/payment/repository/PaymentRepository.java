package groupbuy_service.payment.repository;

import groupbuy_service.payment.domain.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, String> {
    Optional<Payment> findByOrderId(String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.orderId = :orderId")
    Optional<Payment> findByOrderIdWithLock(@Param("orderId") String orderId);

    @Modifying
    @Query(value = """
            INSERT INTO tb_payment (payment_id, order_id, user_id, amount, status, created_at, updated_at)
            VALUES (:paymentId, :orderId, :userId, :amount, 'READY', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            ON CONFLICT (order_id) DO NOTHING
            """, nativeQuery = true)
    int insertIgnoringDuplicate(@Param("paymentId") String paymentId, @Param("orderId") String orderId,
                                @Param("userId") String userId, @Param("amount") BigDecimal amount);
}
