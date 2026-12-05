package inventory_service.operations

import inventory_service.global.error.BusinessException
import inventory_service.global.error.ErrorCode
import inventory_service.repository.InventoryRepository
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

// 인증 없는 로컬 MVP용 조회. 서비스 자신의 DB만 읽는다.
@RestController
@RequestMapping("/ops")
class OperationsController(private val jdbc: JdbcTemplate, private val inventory: InventoryRepository) {
    @GetMapping("/health")
    fun health(): Map<String, String> {
        jdbc.queryForObject("SELECT 1", Int::class.javaObjectType)
        return mapOf("status" to "UP", "service" to "inventory-service")
    }

    @GetMapping("/summary")
    fun summary(): Map<String, Any> = jdbc.queryForMap(
        """
        SELECT (SELECT count(*) FROM tb_outbox_event WHERE status='PENDING') AS pending_outbox,
               (SELECT count(*) FROM tb_outbox_event WHERE status='PUBLISHED') AS published_outbox,
               (SELECT count(*) FROM tb_failed_event) AS failed_events
        """.trimIndent()
    )

    @GetMapping("/inventory/{productId}")
    fun stock(@PathVariable productId: String): Map<String, Any> {
        val item = inventory.findById(productId)
            .orElseThrow { BusinessException(ErrorCode.PRODUCT_NOT_FOUND) }
        return mapOf("productId" to item.productId, "stockQuantity" to item.stockQuantity)
    }
}
