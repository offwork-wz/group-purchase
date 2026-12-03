package inventory_service.outbox

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

enum class OutboxStatus { PENDING, PUBLISHED }

@Entity
@Table(name = "tb_outbox_event")
class OutboxEvent(
    @Column(nullable = false, length = 100)
    val topic: String,
    @Column(name = "message_key", nullable = false, length = 100)
    val messageKey: String,
    @Column(nullable = false, columnDefinition = "TEXT")
    val payload: String,
    @Id
    @Column(name = "outbox_id", length = 36)
    val outboxId: String = UUID.randomUUID().toString(),
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant = Instant.now()
) {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: OutboxStatus = OutboxStatus.PENDING
        private set
    @Column(nullable = false)
    var attempts: Int = 0
        private set
    @Column(name = "next_attempt_at", nullable = false)
    var nextAttemptAt: Instant = createdAt
        private set
    @Column(name = "last_error", columnDefinition = "TEXT")
    var lastError: String? = null
        private set
    @Column(name = "published_at")
    var publishedAt: Instant? = null
        private set

    fun markPublished() {
        attempts++
        status = OutboxStatus.PUBLISHED
        publishedAt = Instant.now()
        lastError = null
    }

    fun scheduleRetry(errorMessage: String) {
        attempts++
        lastError = errorMessage
        val delaySeconds = minOf(60L, 1L shl minOf(attempts, 6))
        nextAttemptAt = Instant.now().plusSeconds(delaySeconds)
    }

    protected constructor() : this("", "", "")
}
