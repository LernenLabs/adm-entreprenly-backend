package online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.repositories;

import online.entreprenly.platform.chatbot.infrastructure.persistence.jpa.entities.ChatOrderPersistenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import online.entreprenly.platform.chatbot.domain.model.valueobjects.OrderStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;


@Repository
public interface ChatOrderPersistenceRepository extends JpaRepository<ChatOrderPersistenceEntity, Long> {

    java.util.List<ChatOrderPersistenceEntity> findByConversationIdOrderByIdDesc(Long conversationId);

    java.util.List<ChatOrderPersistenceEntity> findByConversationIdInOrderByIdDesc(java.util.List<Long> conversationIds);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
            update ChatOrderPersistenceEntity o set o.status = :status, o.updatedAt = :updatedAt
            where o.id = :id and o.status = :expectedStatus
            """)
    int updateStatus(Long id, OrderStatus expectedStatus, OrderStatus status, Timestamp updatedAt);

    @Modifying(clearAutomatically = true)
    @Query("""
            update ChatOrderPersistenceEntity o
            set o.status = :confirmed, o.paymentMethod = :paymentMethod, o.updatedAt = :updatedAt
            where o.id = :id and o.status in (:pending, :confirmed) and o.paymentMethod is null
            """)
    int recordStorefrontPayment(Long id, OrderStatus pending, OrderStatus confirmed,
                                String paymentMethod, Timestamp updatedAt);
}
