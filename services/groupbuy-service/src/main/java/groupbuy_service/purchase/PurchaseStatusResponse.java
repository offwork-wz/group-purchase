package groupbuy_service.purchase;

import groupbuy_service.participation.domain.ParticipationResponse;
import groupbuy_service.order.domain.OrderStatus;
import groupbuy_service.payment.domain.PaymentStatus;
import java.math.BigDecimal;

public record PurchaseStatusResponse(ParticipationResponse participation, OrderView order, PaymentView payment) {
    public record OrderView(String orderId, int quantity, BigDecimal totalPrice, OrderStatus status) {}
    public record PaymentView(String paymentId, BigDecimal amount, PaymentStatus status) {}
}
