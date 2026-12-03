package groupbuy_service.operations;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

/** 인증 없는 로컬 MVP용 상태 조회. 외부 운영망에 노출하지 않는다. */
@RestController
@RequestMapping("/ops")
@RequiredArgsConstructor
public class OperationsController {
    private final JdbcTemplate jdbc;

    @GetMapping("/health")
    public Map<String, String> health() {
        jdbc.queryForObject("SELECT 1", Integer.class);
        return Map.of("status", "UP", "service", "groupbuy-service");
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return jdbc.queryForMap("""
                SELECT (SELECT count(*) FROM tb_outbox_event WHERE status='PENDING') AS pending_outbox,
                       (SELECT count(*) FROM tb_outbox_event WHERE status='PUBLISHED') AS published_outbox,
                       (SELECT count(*) FROM tb_failed_event) AS failed_events
                """);
    }
}
