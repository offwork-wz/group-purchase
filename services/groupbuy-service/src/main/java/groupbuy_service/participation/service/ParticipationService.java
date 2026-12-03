package groupbuy_service.participation.service;

import groupbuy_service.participation.domain.ParticipationRequest;
import groupbuy_service.participation.domain.ParticipationResponse;

public interface ParticipationService {

    ParticipationResponse participate(String groupbuyId, ParticipationRequest request);

    void confirmParticipation(String participationId);

    void failParticipation(String participationId);

    void cancelParticipation(String participationId);

}
