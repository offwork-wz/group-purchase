package groupbuy_service.product.domain;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

public record ProductRequest(
        String productId,
        @NotBlank
        @Size(max = 255)
        String name,
        @NotNull
        @Digits(integer = 13, fraction = 2)
        @Min(0)
        BigDecimal price,
        @Min(1)
        int initialStock
) {
}
