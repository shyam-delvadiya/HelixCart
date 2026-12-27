package com.helixcart.order.api;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Module-owned pagination response for Order endpoints.
 *
 * @param <T> item type contained in the page
 */
@Schema(description = "Paginated order API response data")
public record OrderPageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalItems,
        int totalPages
) {
    public static <T> OrderPageResponse<T> from(Page<T> page) {
        return new OrderPageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
