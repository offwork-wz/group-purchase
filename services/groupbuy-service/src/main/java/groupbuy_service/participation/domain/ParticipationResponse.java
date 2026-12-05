package groupbuy_service.participation.domain;

public record ParticipationResponse(String participationId, String groupbuyId, String productId,
                                    String userId, int quantity, ParticipationStatus status) {
    public static ParticipationResponse from(Participation participation) {
        return new ParticipationResponse(participation.getParticipationId(), participation.getGroupbuyId(),
                participation.getProductId(), participation.getUserId(), participation.getQuantity(), participation.getStatus());
    }
}
