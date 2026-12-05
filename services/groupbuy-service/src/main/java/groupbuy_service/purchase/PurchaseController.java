package groupbuy_service.purchase;

import groupbuy_service.participation.domain.ParticipationResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/participations")
@RequiredArgsConstructor
public class PurchaseController {
    private final PurchaseQueryService queryService;

    @GetMapping("/{participationId}")
    public ParticipationResponse getParticipation(@PathVariable String participationId) {
        return queryService.getParticipation(participationId);
    }

    @GetMapping("/{participationId}/purchase")
    public PurchaseStatusResponse getPurchase(@PathVariable String participationId) {
        return queryService.getPurchase(participationId);
    }
}
