package inventory_service.outbox

import inventory_service.domain.StockDeductionHistory
import inventory_service.domain.StockDeductionStatus
import inventory_service.event.StockDecreasedEvent
import inventory_service.event.StockDecreaseFailedEvent
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.json.JsonMapper

@Service
class StockDeductionOutboxWriter(
    private val repository: OutboxEventRepository,
    private val jsonMapper: JsonMapper
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun enqueue(history: StockDeductionHistory) {
        val (topic, event) = when (history.status) {
            StockDeductionStatus.SUCCESS -> StockDecreasedEvent.TOPIC to StockDecreasedEvent(
                eventId = history.resultEventId,
                occurredAt = history.createdAt,
                participationId = history.participationId,
                productId = history.productId,
                quantity = history.quantity
            )
            StockDeductionStatus.FAILED -> StockDecreaseFailedEvent.TOPIC to StockDecreaseFailedEvent(
                eventId = history.resultEventId,
                occurredAt = history.createdAt,
                participationId = history.participationId,
                productId = history.productId,
                quantity = history.quantity,
                errorCode = checkNotNull(history.errorCode).name,
                errorMessage = checkNotNull(history.errorMessage)
            )
            StockDeductionStatus.PROCESSING -> error("미완료 재고 차감 결과. participationId=${history.participationId}")
        }
        repository.save(OutboxEvent(topic, history.participationId, jsonMapper.writeValueAsString(event)))
    }
}
