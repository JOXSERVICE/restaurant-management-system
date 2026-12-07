package com.restaurant.repository;
import com.restaurant.domain.Menu;
import org.springframework.data.jpa.repository.JpaRepository;
public interface MenuRepository extends JpaRepository<Menu, Long> {}
