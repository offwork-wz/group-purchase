package inventory_service.outbox

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
@ConditionalOnProperty(name = ["outbox.publisher.enabled"], havingValue = "true", matchIfMissing = true)
class OutboxScheduler(
    private val publisher: OutboxPublisher,
    @Value("\${outbox.publisher.batch-size:20}") private val batchSize: Int
) {
    init {
        require(batchSize > 0) { "outbox.publisher.batch-size must be positive" }
    }

    @Scheduled(fixedDelayString = "\${outbox.publisher.poll-interval-ms:1000}")
    fun publishPending() {
        repeat(batchSize) {
            if (!publisher.publishNext()) return
        }
    }
}
