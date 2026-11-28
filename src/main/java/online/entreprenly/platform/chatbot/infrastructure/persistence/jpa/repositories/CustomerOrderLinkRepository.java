package online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.repositories;

import online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.entities.CustomerOrderLink;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerOrderLinkRepository extends JpaRepository<CustomerOrderLink, Long> {
    Optional<CustomerOrderLink> findByCustomerIdAndRequestId(Long customerId, UUID requestId);
    List<CustomerOrderLink> findByCustomerIdOrderByOrderIdDesc(Long customerId);
}
