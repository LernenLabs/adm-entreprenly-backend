package online.entreprenly.platform.chatbot.interfaces.rest;

import online.entreprenly.platform.chatbot.application.commandservices.ChatOrderCommandService;
import online.entreprenly.platform.chatbot.application.internal.outboundservices.acl.SellerEmailResolver;
import online.entreprenly.platform.chatbot.application.queryservices.ChatOrderQueryService;
import online.entreprenly.platform.chatbot.application.queryservices.ConversationQueryService;
import online.entreprenly.platform.chatbot.domain.model.aggregates.ChatOrder;
import online.entreprenly.platform.chatbot.application.internal.commandservices.StorefrontPaymentService;
import online.entreprenly.platform.chatbot.application.internal.commandservices.CustomerOrderService;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderStatus;
import online.entreprenly.platform.chatbot.domain.model.queries.GetConversationByIdQuery;
import online.entreprenly.platform.chatbot.domain.model.queries.GetAllChatOrdersQuery;
import online.entreprenly.platform.chatbot.domain.model.queries.GetChatOrderByIdQuery;
import online.entreprenly.platform.chatbot.interfaces.rest.resources.ChatOrderResource;
import online.entreprenly.platform.chatbot.interfaces.rest.resources.CreateChatOrderResource;
import online.entreprenly.platform.chatbot.interfaces.rest.resources.UpdateChatOrderResource;
import online.entreprenly.platform.chatbot.interfaces.rest.transform.ChatOrderResourceFromEntityAssembler;
import online.entreprenly.platform.chatbot.interfaces.rest.transform.CreateChatOrderCommandFromResourceAssembler;
import online.entreprenly.platform.chatbot.interfaces.rest.transform.UpdateChatOrderCommandFromResourceAssembler;
import online.entreprenly.platform.shared.interfaces.rest.transform.ResponseEntityAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@RestController
@RequestMapping(value = "/api/v1/chat-orders", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Chatbot - Chat Orders", description = "Conversation order endpoints")
public class ChatOrdersController {

    private final ChatOrderCommandService commandService;
    private final ChatOrderQueryService queryService;
    private final SellerEmailResolver sellerEmailResolver;
    private final ChatbotSubscriptionGuard subscriptionGuard;
    private final ConversationQueryService conversationQueryService;
    private final StorefrontPaymentService storefrontPayments;
    private final CustomerOrderService customerOrders;

    public ChatOrdersController(ChatOrderCommandService commandService,
                                ChatOrderQueryService queryService,
                                SellerEmailResolver sellerEmailResolver,
                                ChatbotSubscriptionGuard subscriptionGuard,
                                ConversationQueryService conversationQueryService,
                                StorefrontPaymentService storefrontPayments,
                                CustomerOrderService customerOrders) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.sellerEmailResolver = sellerEmailResolver;
        this.subscriptionGuard = subscriptionGuard;
        this.conversationQueryService = conversationQueryService;
        this.storefrontPayments = storefrontPayments;
        this.customerOrders = customerOrders;
    }

    @GetMapping
    @Operation(summary = "List chat orders", description = "Retrieves orders for the authenticated seller.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponse(responseCode = "200", description = "Orders found")
    public ResponseEntity<List<ChatOrderResource>> getAllOrders(Authentication authentication) {
        if (!subscriptionGuard.canAccess(authentication)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        var sellerId = sellerEmailResolver.resolveSellerId(
                authentication != null ? authentication.getName() : "").orElse(0L);
        var sellerOrders = queryService.handle(new GetAllChatOrdersQuery(sellerId));
        var contacts = customerOrders.contactsFor(sellerOrders);
        var orders = sellerOrders.stream()
                .map(order -> ChatOrderResourceFromEntityAssembler.toResourceFromEntity(order, contacts.get(order.getId())))
                .toList();
        return ResponseEntity.ok(orders);
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "Get chat order by ID",
            description = "Retrieves a single chat order by its unique identifier.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Order found",
                    content = @Content(schema = @Schema(implementation = ChatOrderResource.class))),
            @ApiResponse(responseCode = "404", description = "Order not found", content = @Content)
    })
    public ResponseEntity<ChatOrderResource> getOrderById(@PathVariable Long orderId,
                                                          Authentication authentication) {
        if (!subscriptionGuard.canAccess(authentication)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return queryService.handle(new GetChatOrderByIdQuery(orderId))
                .filter(order -> canAccessOrder(order, authentication))
                .map(this::withContact)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @Operation(summary = "Create a chat order",
            description = "Creates a new chat order from a conversation.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Order created",
                    content = @Content(schema = @Schema(implementation = ChatOrderResource.class))),
            @ApiResponse(responseCode = "400", description = "Invalid input data")
    })
    public ResponseEntity<?> createOrder(@Valid @RequestBody CreateChatOrderResource resource,
                                         Authentication authentication) {
        if (!subscriptionGuard.canAccess(authentication)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        var command = CreateChatOrderCommandFromResourceAssembler.toCommandFromResource(resource);
        var result = commandService.handle(command);
        return ResponseEntityAssembler.toResponseEntityFromResult(
                result, ChatOrderResourceFromEntityAssembler::toResourceFromEntity, HttpStatus.CREATED);
    }

    @PutMapping("/{orderId}")
    @Operation(summary = "Update a chat order",
            description = "Updates the status or details of an existing chat order.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Order updated",
                    content = @Content(schema = @Schema(implementation = ChatOrderResource.class))),
            @ApiResponse(responseCode = "404", description = "Order not found", content = @Content)
    })
    public ResponseEntity<?> updateOrder(@PathVariable Long orderId,
                                         @Valid @RequestBody UpdateChatOrderResource resource,
                                         Authentication authentication) {
        if (!subscriptionGuard.canAccess(authentication)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        var order = queryService.handle(new GetChatOrderByIdQuery(orderId));
        if (order.isEmpty() || !canAccessOrder(order.get(), authentication)) {
            return ResponseEntity.notFound().build();
        }
        var command = UpdateChatOrderCommandFromResourceAssembler.toCommandFromResource(orderId, resource);
        var result = order.get().isStorefront() && resource.status() == OrderStatus.CONFIRMED
                ? storefrontPayments.confirm(order.get(), resource.paymentMethod())
                : commandService.handle(command);
        return ResponseEntityAssembler.toResponseEntityFromResult(
                result, this::withContact, HttpStatus.OK);
    }

    private ChatOrderResource withContact(ChatOrder order) {
        var contact = customerOrders.contactsFor(List.of(order)).get(order.getId());
        return ChatOrderResourceFromEntityAssembler.toResourceFromEntity(order, contact);
    }

    private boolean canAccessOrder(ChatOrder order, Authentication authentication) {
        if (!order.isStorefront()) return true;
        var sellerId = sellerEmailResolver.resolveSellerId(authentication.getName());
        return sellerId.isPresent()
                && conversationQueryService.handle(new GetConversationByIdQuery(order.getConversationId()))
                .filter(conversation -> sellerId.get().equals(conversation.getSellerId())).isPresent();
    }
}