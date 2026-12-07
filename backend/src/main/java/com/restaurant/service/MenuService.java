package com.restaurant.service;

import com.restaurant.domain.MenuItem;
import com.restaurant.dto.ApiDtos.MenuItemResponse;
import com.restaurant.repository.MenuItemRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MenuService {
    private final MenuItemRepository menuItemRepository;
    private final Map<Long, MenuItem> itemsById = new HashMap<>();

    public MenuService(MenuItemRepository menuItemRepository) {
        this.menuItemRepository = menuItemRepository;
    }

    public synchronized List<MenuItemResponse> displayMenu() {
        List<MenuItem> items = menuItemRepository.findAll().stream()
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .toList();
        itemsById.clear();
        items.forEach(item -> itemsById.put(item.getItemID(), item));
        return items.stream().map(this::toResponse).toList();
    }

    public synchronized List<MenuItem> findItems(List<Long> ids) {
        if (itemsById.size() != menuItemRepository.count()) {
            displayMenu();
        }
        return ids.stream().map(id -> {
            MenuItem item = itemsById.get(id);
            if (item == null) throw new NotFoundException("Menu item " + id + " was not found");
            return item;
        }).toList();
    }

    public MenuItemResponse toResponse(MenuItem item) {
        return new MenuItemResponse(item.getItemID(), item.getName(), item.getPrice());
    }
}
