package online.entreprenly.platform.chatbot.application.internal.commandservices;

import online.entreprenly.platform.chatbot.application.queryservices.ConversationQueryService;
import online.entreprenly.platform.chatbot.domain.model.aggregates.ChatOrder;
import online.entreprenly.platform.chatbot.domain.model.queries.GetConversationByIdQuery;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderStatus;
import online.entreprenly.platform.chatbot.domain.repositories.ChatOrderRepository;
import online.entreprenly.platform.iam.interfaces.acl.IamContextFacade;
import online.entreprenly.platform.inventory.application.acl.StorefrontInventory;
import online.entreprenly.platform.sales.interfaces.acl.SalesContextFacade;
import online.entreprenly.platform.shared.application.result.ApplicationError;
import online.entreprenly.platform.shared.application.result.Result;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.util.Set;

@Service
public class StorefrontPaymentService {
    private static final Set<String> PAYMENT_METHODS = Set.of("CASH", "YAPE", "PLIN", "CARD");

    private final ChatOrderRepository orders;
    private final ConversationQueryService conversations;
    private final IamContextFacade iam;
    private final StorefrontInventory inventory;
    private final SalesContextFacade sales;

    public StorefrontPaymentService(ChatOrderRepository orders, ConversationQueryService conversations,
                                    IamContextFacade iam, StorefrontInventory inventory, SalesContextFacade sales) {
        this.orders = orders;
        this.conversations = conversations;
        this.iam = iam;
        this.inventory = inventory;
        this.sales = sales;
    }

    @Transactional
    public Result<ChatOrder, ApplicationError> confirm(ChatOrder order, String method) {
        if (method == null || !PAYMENT_METHODS.contains(method)) {
            return Result.failure(ApplicationError.validationError("paymentMethod", "Select the verified payment method"));
        }
        var sellerId = conversations.handle(new GetConversationByIdQuery(order.getConversationId()))
                .map(conversation -> conversation.getSellerId()).orElse(null);
        if (sellerId == null) return Result.failure(ApplicationError.notFound("Store", "order seller"));
        var owner = iam.lockMerchantOwnerEmail(sellerId);
        if (owner.isBlank()) return Result.failure(ApplicationError.notFound("Store", "order seller"));

        if (!orders.recordStorefrontPayment(order.getId(), method)) {
            var latest = orders.findById(order.getId());
            if (latest.isPresent() && latest.get().getStatus() == OrderStatus.CONFIRMED
                    && method.equals(latest.get().getPaymentMethod())) {
                return Result.success(latest.get());
            }
            return Result.failure(ApplicationError.conflict("Order", "The order changed or has another payment method"));
        }

        var stock = order.getItems().stream()
                .map(item -> new StorefrontInventory.Line(item.productId(), item.productType(), item.quantity()))
                .toList();
        if (!inventory.deduct(owner, stock)) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return Result.failure(ApplicationError.conflict("Stock", "Insufficient stock to confirm this order"));
        }
        var lines = order.getItems().stream().map(item -> new SalesContextFacade.StorefrontLine(
                item.productId(), item.productName(), item.productType(), item.quantity(), item.unitPrice())).toList();
        if (!sales.registerStorefrontSale(owner, sellerId, method, lines)) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return Result.failure(ApplicationError.unexpected("sale", "The order sale could not be registered"));
        }
        order.recordStorefrontPayment(method);
        return Result.success(order);
    }
}
