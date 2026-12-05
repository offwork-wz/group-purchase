package groupbuy_service.payment.service;

import groupbuy_service.order.event.OrderCreatedEvent;
import groupbuy_service.order.event.OrderInfo;
import groupbuy_service.payment.domain.Payment;
import groupbuy_service.payment.domain.PaymentStatus;
import groupbuy_service.payment.event.PaymentCompletedEvent;
import groupbuy_service.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService{

    private final PaymentRepository paymentRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    public void createPayments(OrderCreatedEvent event) {
        log.info("결제정보 생성: groupbuyId={}, ordersCount={}", event.groupbuyId(), event.orders().size());

        // 겹치는 주문 묶음이 역순으로 재전달돼도 잠금 순서를 일정하게 유지한다.
        for (OrderInfo orderInfo : event.orders().stream().sorted(Comparator.comparing(OrderInfo::orderId)).toList()) {
            paymentRepository.insertIgnoringDuplicate(UUID.randomUUID().toString(),
                    orderInfo.orderId(), orderInfo.userId(), orderInfo.totalPrice());
            Payment payment = paymentRepository.findByOrderIdWithLock(orderInfo.orderId())
                    .orElseThrow(() -> new IllegalStateException("결제 생성 후 조회 실패: " + orderInfo.orderId()));
            if (!payment.getUserId().equals(orderInfo.userId()) ||
                    payment.getAmount().compareTo(orderInfo.totalPrice()) != 0) {
                log.warn("중복 결제 요청 내용 불일치, 최초 결과 유지: orderId={}", orderInfo.orderId());
            }
            if (payment.getStatus() == PaymentStatus.READY) {
                payment.setStatus("user-fail".equals(payment.getUserId())
                        ? PaymentStatus.FAILED : PaymentStatus.SUCCESS);
            }
            // 중복에도 최초 결과를 Outbox로 재발행하며 외부 결제를 다시 수행하지 않는다.
            eventPublisher.publishEvent(PaymentCompletedEvent.of(
                    payment.getPaymentId(),
                    payment.getOrderId(),
                    payment.getUserId(),
                    payment.getStatus()
            ));
        }
    }



}
