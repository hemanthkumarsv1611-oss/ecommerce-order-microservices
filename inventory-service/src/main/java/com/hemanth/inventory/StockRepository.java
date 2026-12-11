package com.hemanth.inventory;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<StockItem, String> {

    /**
     * Reserves stock in ONE atomic SQL statement:
     *   UPDATE stock_items SET available = available - ? WHERE sku = ? AND available >= ?
     *
     * The check ("is there enough?") and the change happen together inside the database, so two
     * orders arriving at the same moment cannot both take the last unit. Returns the number of
     * rows changed: 1 = reserved, 0 = not enough stock (or unknown SKU).
     *
     * Compare with a naive version: read the stock in Java, check it, then save. Between the
     * read and the save another request can do the same, and both succeed (overselling).
     */
    @Modifying
    @Query("update StockItem s set s.available = s.available - :quantity "
            + "where s.sku = :sku and s.available >= :quantity")
    int reserve(@Param("sku") String sku, @Param("quantity") int quantity);

    @Modifying
    @Query("update StockItem s set s.available = s.available + :quantity where s.sku = :sku")
    int release(@Param("sku") String sku, @Param("quantity") int quantity);
}
