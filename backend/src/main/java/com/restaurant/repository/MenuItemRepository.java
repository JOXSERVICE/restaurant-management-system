package com.restaurant.repository;
import com.restaurant.domain.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.math.BigDecimal;
import java.util.List;
public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {
    List<MenuItem> findAllByActiveTrueAndAvailableTrueAndPriceGreaterThanOrderByNameAsc(BigDecimal price);
    List<MenuItem> findAllByOrderByNameAsc();
}
