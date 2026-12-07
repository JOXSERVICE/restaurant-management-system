package com.restaurant.repository;
import com.restaurant.domain.Chef;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ChefRepository extends JpaRepository<Chef, Long> {}
