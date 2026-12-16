package com.rodrilang.librarymanager.store.repository;

import com.rodrilang.librarymanager.store.dto.StorefrontCommercialCategoryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class StorefrontCommercialCategoryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    /** Public categories used by published, active and priced inventory; include ancestors for navigation. */
    public List<StorefrontCommercialCategoryResponse> findForStore(Long storeId) {
        String sql = """
                WITH RECURSIVE used_categories AS (
                    SELECT DISTINCT ic.category_id AS id
                    FROM bookstore_stores bs
                    JOIN store_publications sp ON sp.store_id = bs.id AND sp.published = TRUE
                    JOIN inventory i ON i.id = sp.inventory_id AND i.active = TRUE
                    JOIN books b ON b.id = i.book_id AND b.active = TRUE
                    JOIN inventory_commercial_categories ic ON ic.inventory_id = i.id AND ic.bookstore_id = bs.bookstore_id
                    WHERE bs.id = :storeId
                      AND EXISTS (SELECT 1 FROM inventory_prices ip WHERE ip.inventory_id = i.id AND ip.effective_from <= CURRENT_DATE)
                ), category_tree AS (
                    SELECT c.id, c.name, c.parent_id, c.bookstore_id
                    FROM bookstore_commercial_categories c
                    JOIN used_categories u ON u.id = c.id
                    JOIN bookstore_stores bs ON bs.bookstore_id = c.bookstore_id AND bs.id = :storeId
                    UNION
                    SELECT p.id, p.name, p.parent_id, p.bookstore_id
                    FROM bookstore_commercial_categories p
                    JOIN category_tree child ON child.parent_id = p.id AND child.bookstore_id = p.bookstore_id
                )
                SELECT DISTINCT id, name, parent_id FROM category_tree ORDER BY name, id
                """;
        return jdbc.query(sql, new MapSqlParameterSource("storeId", storeId),
                (rs, row) -> new StorefrontCommercialCategoryResponse(
                        rs.getLong("id"), rs.getString("name"), rs.getObject("parent_id", Long.class)));
    }
}
