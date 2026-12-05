package groupbuy_service;

import groupbuy_service.participation.service.ParticipationService;
import groupbuy_service.participation.domain.ParticipationRequest;
import groupbuy_service.participation.domain.ParticipationResponse;
import org.springframework.http.ResponseEntity;
import java.net.URI;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/groupbuy")
@RequiredArgsConstructor
public class ParticipationController {

    private final ParticipationService participationService;

    @PostMapping("/{groupbuyId}/participate")
    public ResponseEntity<ParticipationResponse> participate(
            @PathVariable String groupbuyId,
            @Valid @RequestBody ParticipationRequest request
    ) {
        ParticipationResponse response = participationService.participate(groupbuyId, request);
        return ResponseEntity.accepted().location(URI.create("/participations/" + response.participationId()))
                .body(response);
    }



}
