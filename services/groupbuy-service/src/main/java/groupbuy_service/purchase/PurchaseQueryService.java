package groupbuy_service.purchase;

import groupbuy_service.global.BusinessException;
import groupbuy_service.global.ErrorCode;
import groupbuy_service.order.repository.OrderRepository;
import groupbuy_service.participation.domain.ParticipationResponse;
import groupbuy_service.participation.repository.ParticipationRepository;
import groupbuy_service.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@RequiredArgsConstructor
public class PurchaseQueryService {
    private final ParticipationRepository participations;
    private final OrderRepository orders;
    private final PaymentRepository payments;

    @Transactional(readOnly = true)
    public ParticipationResponse getParticipation(String participationId) {
        return ParticipationResponse.from(participations.findById(participationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARTICIPATION_NOT_FOUND)));
    }

    // 같은 서비스 DB의 읽기 전용 조합. 각 조회가 하나의 스냅샷을 사용한다.
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PurchaseStatusResponse getPurchase(String participationId) {
        ParticipationResponse participation = ParticipationResponse.from(participations.findById(participationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PARTICIPATION_NOT_FOUND)));
        var order = orders.findByParticipationId(participationId).orElse(null);
        if (order == null) return new PurchaseStatusResponse(participation, null, null);
        var payment = payments.findByOrderId(order.getOrderId()).orElse(null);
        return new PurchaseStatusResponse(participation,
                new PurchaseStatusResponse.OrderView(order.getOrderId(), order.getQuantity(), order.getTotalPrice(), order.getStatus()),
                payment == null ? null : new PurchaseStatusResponse.PaymentView(payment.getPaymentId(), payment.getAmount(), payment.getStatus()));
    }
}
