package groupbuy_service.participation.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ParticipationRequest(
    @NotBlank
    @Size(max = 36)
    String productId,
    @NotBlank
    @Size(max = 36)
    String userId,
    @Positive
    int quantity
) {
}
