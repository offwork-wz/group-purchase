package inventory_service.event

import inventory_service.global.reconciliation.DltReconciliationService
import inventory_service.service.InventoryService
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.BackOff
import org.springframework.kafka.annotation.DltHandler
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.annotation.RetryableTopic
import org.springframework.kafka.retrytopic.DltStrategy
import org.springframework.kafka.support.KafkaHeaders
import org.springframework.messaging.handler.annotation.Header
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException

@Component
class ParticipationEventListener(
    private val inventoryService: InventoryService,
    private val dltReconciliationService: DltReconciliationService
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @RetryableTopic(
        attempts = "3",
        backOff = BackOff(delay = 1000, multiplier = 2.0, maxDelay = 20000),
        exclude = [JacksonException::class],
        dltStrategy = DltStrategy.FAIL_ON_ERROR,
        autoCreateTopics = "true"
    )
    @KafkaListener(topics = [ParticipationRequestedEvent.TOPIC], groupId = "inventory-service-group")
    fun onParticipationRequested(event: ParticipationRequestedEvent) {
        inventoryService.deductStockForParticipation(
            event.participationId, event.groupbuyId, event.productId, event.userId, event.quantity
        )
    }

    @DltHandler
    fun handleDlt(
        event: ParticipationRequestedEvent,
        @Header(value = KafkaHeaders.ORIGINAL_TOPIC, required = false) originalTopic: String?,
        @Header(value = KafkaHeaders.ORIGINAL_PARTITION, required = false) originalPartition: Int?,
        @Header(value = KafkaHeaders.ORIGINAL_OFFSET, required = false) originalOffset: Long?,
        @Header(value = KafkaHeaders.EXCEPTION_MESSAGE, required = false) exceptionMessage: String?
    ) {
        val topic = originalTopic ?: ParticipationRequestedEvent.TOPIC
        val errorMessage = exceptionMessage ?: "FailedEvent: ParticipationRequestedEvent"

        log.error("[DLT] 참여 요청 처리 최종 실패. topic={}, error={}, content={}", topic, errorMessage, event)
        dltReconciliationService.logFailedEvent(topic, originalPartition, originalOffset, event, errorMessage)
    }

}
