package online.entreprenly.platform.chatbot.interfaces.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import online.entreprenly.platform.chatbot.application.internal.commandservices.CustomerOrderService;
import online.entreprenly.platform.chatbot.domain.model.aggregates.ChatOrder;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderStatus;
import online.entreprenly.platform.chatbot.interfaces.rest.resources.OrderItemResource;
import online.entreprenly.platform.shared.interfaces.rest.transform.ResponseEntityAssembler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customer-orders")
public class CustomerOrdersController {
    private final CustomerOrderService orders;

    public CustomerOrdersController(CustomerOrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    public ResponseEntity<?> submit(Authentication authentication, @Valid @RequestBody OrderRequest request) {
        var lines = request.items().stream()
                .map(item -> new CustomerOrderService.Line(item.id(), item.productType(), item.quantity()))
                .toList();
        return ResponseEntityAssembler.toResponseEntityFromResult(
                orders.submit(authentication.getName(), request.requestId(), lines), OrderView::from, HttpStatus.CREATED);
    }

    @GetMapping
    public List<OrderView> list(Authentication authentication) {
        return orders.list(authentication.getName()).stream().map(OrderView::from).toList();
    }

    public record OrderRequest(@NotNull UUID requestId,
                               @NotEmpty @Size(max = 100) List<@NotNull @Valid LineRequest> items) {}

    public record LineRequest(@NotNull @Positive Long id,
                              @NotNull @Pattern(regexp = "unit|weight") String productType,
                              @NotNull @Positive Integer quantity) {}

    public record OrderView(Long id, String orderNumber, List<OrderItemResource> items,
                            double total, OrderStatus status, Instant createdAt) {
        static OrderView from(ChatOrder order) {
            var items = order.getItems().stream()
                    .map(item -> new OrderItemResource(item.productName(), item.quantity(), item.unitPrice()))
                    .toList();
            return new OrderView(order.getId(), order.getOrderNumber(), items, order.getTotal(),
                    order.getStatus(), order.getCreatedAt());
        }
    }
}
