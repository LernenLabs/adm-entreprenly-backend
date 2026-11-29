package online.entreprenly.platform.chatbot.application.internal.commandservices;

import online.entreprenly.platform.chatbot.application.commandservices.ChatOrderCommandService;
import online.entreprenly.platform.chatbot.domain.model.aggregates.ChatOrder;
import online.entreprenly.platform.chatbot.domain.model.aggregates.Conversation;
import online.entreprenly.platform.chatbot.domain.model.commands.CreateChatOrderCommand;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderItem;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderStatus;
import online.entreprenly.platform.chatbot.domain.repositories.ChatOrderRepository;
import online.entreprenly.platform.chatbot.domain.repositories.ConversationRepository;
import online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.entities.CustomerOrderLink;
import online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.repositories.CustomerOrderLinkRepository;
import online.entreprenly.platform.iam.interfaces.acl.IamContextFacade;
import online.entreprenly.platform.inventory.application.queryservices.PublicCatalogQueryService;
import online.entreprenly.platform.inventory.domain.model.entities.CatalogProduct;
import online.entreprenly.platform.inventory.domain.model.queries.GetPublicCatalogQuery;
import org.springframework.beans.factory.annotation.Value;
import online.entreprenly.platform.shared.application.result.ApplicationError;
import online.entreprenly.platform.shared.application.result.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CustomerOrderService {
    private final IamContextFacade iam;
    private final PublicCatalogQueryService catalog;
    private final ConversationRepository conversations;
    private final ChatOrderRepository orders;
    private final CustomerOrderLinkRepository links;
    private final ChatOrderCommandService commands;
    private final String storeOwnerEmail;

    public CustomerOrderService(IamContextFacade iam, PublicCatalogQueryService catalog,
                                ConversationRepository conversations, ChatOrderRepository orders,
                                CustomerOrderLinkRepository links, ChatOrderCommandService commands,
                                @Value("${inventory.public-catalog.owner-email:test.beta@entreprenly.online}")
                                String storeOwnerEmail) {
        this.iam = iam;
        this.catalog = catalog;
        this.conversations = conversations;
        this.orders = orders;
        this.links = links;
        this.commands = commands;
        this.storeOwnerEmail = storeOwnerEmail;
    }

    @Transactional
    public Result<ChatOrder, ApplicationError> submit(String email, UUID requestId, List<Line> lines) {
        Long customerId = iam.lockCustomerIdByEmail(email);
        if (customerId == 0L) return Result.failure(ApplicationError.notFound("Customer", email));
        var previous = links.findByCustomerIdAndRequestId(customerId, requestId);
        if (previous.isPresent()) {
            return orders.findById(previous.get().getOrderId())
                    .<Result<ChatOrder, ApplicationError>>map(Result::success)
                    .orElseGet(() -> Result.failure(ApplicationError.notFound("Order", requestId.toString())));
        }

        var quantities = new LinkedHashMap<ProductKey, Long>();
        for (var line : lines) {
            quantities.merge(new ProductKey(line.productType(), line.id()), (long) line.quantity(), Long::sum);
        }
        var available = catalog.handle(new GetPublicCatalogQuery(storeOwnerEmail)).stream()
                .collect(Collectors.toMap(p -> new ProductKey(p.productType().getValue(), p.id()), p -> p));
        var items = new ArrayList<OrderItem>();
        for (var entry : quantities.entrySet()) {
            CatalogProduct product = available.get(entry.getKey());
            var quantity = entry.getValue();
            if (product == null || quantity > Integer.MAX_VALUE || quantity > product.stock()) {
                return Result.failure(ApplicationError.conflict("Stock", "One or more products are out of stock"));
            }
            items.add(new OrderItem(product.name(), quantity.intValue(), product.price(),
                    product.id(), product.productType().getValue()));
        }

        var sellerId = iam.fetchUserIdByOwnerEmail(storeOwnerEmail);
        if (sellerId == 0L) return Result.failure(ApplicationError.notFound("Store", "public catalog"));
        // The empty phone keeps app orders separate from inbound WhatsApp conversations.
        var conversation = conversations.save(new Conversation(sellerId, "", "Cliente de Entreprenly Compras"));
        var orderNumber = "APP-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        var order = commands.handle(new CreateChatOrderCommand(conversation.getId(), orderNumber, items,
                null, null, OrderStatus.PENDING)).toOptional().orElseThrow();
        links.save(new CustomerOrderLink(order.getId(), customerId, requestId));
        return Result.success(order);
    }

    @Transactional(readOnly = true)
    public List<ChatOrder> list(String email) {
        var customerId = iam.fetchUserIdByEmail(email);
        return links.findByCustomerIdOrderByOrderIdDesc(customerId).stream()
                .map(link -> orders.findById(link.getOrderId()).orElse(null))
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, IamContextFacade.CustomerContact> contactsFor(List<ChatOrder> sellerOrders) {
        var ids = sellerOrders.stream().filter(ChatOrder::isStorefront).map(ChatOrder::getId).toList();
        if (ids.isEmpty()) return Map.of();
        var orderLinks = links.findAllById(ids);
        var contacts = iam.customerContacts(orderLinks.stream()
                .map(CustomerOrderLink::getCustomerId).collect(Collectors.toSet()));
        return orderLinks.stream().filter(link -> contacts.containsKey(link.getCustomerId()))
                .collect(Collectors.toMap(CustomerOrderLink::getOrderId, link -> contacts.get(link.getCustomerId())));
    }

    public record Line(Long id, String productType, int quantity) {}

    private record ProductKey(String type, Long id) {}
}
