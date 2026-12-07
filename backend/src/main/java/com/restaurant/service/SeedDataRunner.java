package com.restaurant.service;

import com.restaurant.domain.*;
import com.restaurant.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Component
public class SeedDataRunner implements CommandLineRunner {
    private final MenuRepository menuRepository;
    private final MenuItemRepository menuItemRepository;
    private final ChefRepository chefRepository;
    private final CashierRepository cashierRepository;
    private final CustomerRepository customerRepository;

    public SeedDataRunner(MenuRepository menuRepository, MenuItemRepository menuItemRepository,
                          ChefRepository chefRepository, CashierRepository cashierRepository,
                          CustomerRepository customerRepository) {
        this.menuRepository = menuRepository;
        this.menuItemRepository = menuItemRepository;
        this.chefRepository = chefRepository;
        this.cashierRepository = cashierRepository;
        this.customerRepository = customerRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (menuRepository.count() == 0) menuRepository.save(new Menu());
        if (menuItemRepository.count() == 0) {
            Menu menu = menuRepository.findAll().get(0);
            List.of(
                    new MenuItem("Classic Cheeseburger", price("12.50")),
                    new MenuItem("Grilled Chicken Sandwich", price("11.00")),
                    new MenuItem("Margherita Pizza", price("14.00")),
                    new MenuItem("Pepperoni Pizza", price("16.50")),
                    new MenuItem("Caesar Salad", price("9.50")),
                    new MenuItem("Fish and Chips", price("15.00")),
                    new MenuItem("Tomato Basil Soup", price("7.00")),
                    new MenuItem("French Fries", price("4.50")),
                    new MenuItem("Chocolate Brownie", price("6.00")),
                    new MenuItem("Lemonade", price("3.50"))
            ).forEach(menu::addItem);
            menuRepository.save(menu);
        }
        if (chefRepository.count() == 0) chefRepository.save(new Chef("Alex Chef"));
        if (cashierRepository.count() == 0) cashierRepository.save(new Cashier("Jordan Cashier"));
        if (customerRepository.count() == 0) {
            Menu menu = menuRepository.findAll().get(0);
            customerRepository.saveAll(List.of(
                    new Customer("Taylor Customer", menu), new Customer("Morgan Customer", menu)));
        }
    }

    private BigDecimal price(String value) { return new BigDecimal(value); }
}
