package com.helixcart.order.infrastructure;

import com.helixcart.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data repository for order persistence.
 *
 * <p>Paginated search fetches order IDs first and then hydrates items with
 * {@link #findWithItemsByIdIn(Collection)} to avoid both N+1 queries and
 * Hibernate in-memory pagination over collection fetches.
 */
interface JpaOrderRepository extends JpaRepository<OrderEntity, UUID> {

    @EntityGraph(attributePaths = "items")
    Optional<OrderEntity> findWithItemsById(UUID id);

    @EntityGraph(attributePaths = "items")
    Optional<OrderEntity> findWithItemsByOrderNumberIgnoreCase(String orderNumber);

    @EntityGraph(attributePaths = "items")
    List<OrderEntity> findWithItemsByIdIn(Collection<UUID> ids);

    @Query("""
            select o.id
            from OrderEntity o
            where (:customerId is null or o.customerId = :customerId)
              and (:status is null or o.status = :status)
            """)
    Page<UUID> searchIds(
            @Param("customerId") UUID customerId,
            @Param("status") OrderStatus status,
            Pageable pageable);
}
