
package groupbuy_service;

import groupbuy_service.groupbuy.domain.Groupbuy;
import groupbuy_service.groupbuy.dto.GroupbuyCreateRequest;
import groupbuy_service.groupbuy.dto.GroupbuyResponse;
import groupbuy_service.groupbuy.service.GroupbuyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import org.springframework.http.ResponseEntity;
import java.net.URI;

@RestController
@RequestMapping("/groupbuy")
@RequiredArgsConstructor
public class GroupbuyController {

    private final GroupbuyService groupbuyService;

    @GetMapping("/{groupbuyId}")
    public GroupbuyResponse getGroupbuy(@PathVariable String groupbuyId) {
        return groupbuyService.getGroupbuy(groupbuyId);
    }

    @PostMapping
    public ResponseEntity<GroupbuyResponse> createGroupbuy(@Valid @RequestBody GroupbuyCreateRequest request) {
        Groupbuy groupbuy = groupbuyService.createGroupbuy(
                request.getProductId(),
                request.getTargetQuantity(),
                request.getStartAt(),
                request.getEndAt()
        );
        return ResponseEntity.created(URI.create("/groupbuy/" + groupbuy.getGroupbuyId()))
                .body(GroupbuyResponse.from(groupbuy));
    }

    @PostMapping("/{groupbuyId}/open")
    public GroupbuyResponse openGroupbuy(@PathVariable String groupbuyId) {
        groupbuyService.openGroupbuy(groupbuyId);
        return groupbuyService.getGroupbuy(groupbuyId);
    }

}
