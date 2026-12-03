package inventory_service.outbox

import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

@Service
class OutboxPublisher(
    private val repository: OutboxEventRepository,
    private val kafkaTemplate: KafkaTemplate<String, String>
) {
    private val log = KotlinLogging.logger {}

    @Transactional
    fun publishNext(): Boolean {
        val event = repository.findNextForUpdate() ?: return false
        try {
            kafkaTemplate.send(event.topic, event.messageKey, event.payload).get(12, TimeUnit.SECONDS)
            event.markPublished()
            log.debug { "Outbox published: id=${event.outboxId}, topic=${event.topic}" }
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IllegalStateException("Outbox publishing interrupted: ${event.outboxId}", e)
        } catch (e: ExecutionException) {
            retry(event, e)
        } catch (e: TimeoutException) {
            retry(event, e)
        } catch (e: org.springframework.kafka.KafkaException) {
            retry(event, e)
        } catch (e: org.apache.kafka.common.KafkaException) {
            retry(event, e)
        }
        return true
    }

    private fun retry(event: OutboxEvent, cause: Exception) {
        event.scheduleRetry(cause.toString())
        log.warn(cause) {
            "Outbox publish failed; kept PENDING: id=${event.outboxId}, topic=${event.topic}, " +
                "attempts=${event.attempts}, nextAttemptAt=${event.nextAttemptAt}"
        }
    }
}
