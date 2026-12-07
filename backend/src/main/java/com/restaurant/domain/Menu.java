package com.restaurant.domain;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "restaurant_menu")
public class Menu {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long menuID;

    @OneToMany(mappedBy = "menu", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<MenuItem> items = new ArrayList<>();

    public Menu() {}

    public Long getMenuID() { return menuID; }
    public List<MenuItem> getItems() { return items; }
    public void addItem(MenuItem item) {
        items.add(item);
        item.setMenu(this);
    }
}
