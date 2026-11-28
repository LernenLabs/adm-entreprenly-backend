package online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Entity
@Table(name = "customer_order_links", uniqueConstraints = @UniqueConstraint(columnNames = {"customer_id", "request_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerOrderLink {
    @Id
    private Long orderId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    public CustomerOrderLink(Long orderId, Long customerId, UUID requestId) {
        this.orderId = orderId;
        this.customerId = customerId;
        this.requestId = requestId;
    }
}
