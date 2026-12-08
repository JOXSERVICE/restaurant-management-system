package com.restaurant.service;

import com.restaurant.domain.MenuItem;
import com.restaurant.domain.Menu;
import com.restaurant.domain.Manager;
import com.restaurant.dto.ApiDtos.MenuItemResponse;
import com.restaurant.dto.ApiDtos.MenuItemRequest;
import com.restaurant.dto.ApiDtos.MenuItemAvailabilityRequest;
import com.restaurant.dto.ApiDtos.ManagerResponse;
import com.restaurant.dto.ApiDtos.MenuResponse;
import com.restaurant.dto.ApiDtos.MenuItemDeleteResponse;
import com.restaurant.repository.ManagerRepository;
import com.restaurant.repository.MenuRepository;
import com.restaurant.repository.MenuItemRepository;
import com.restaurant.repository.OrderItemRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.math.BigDecimal;

@Service
public class MenuService {
    private final MenuItemRepository menuItemRepository;
    private final MenuRepository menuRepository;
    private final ManagerRepository managerRepository;
    private final OrderItemRepository orderItemRepository;
    private final Map<Long, MenuItem> itemsById = new HashMap<>();

    public MenuService(MenuItemRepository menuItemRepository, MenuRepository menuRepository,
                       ManagerRepository managerRepository, OrderItemRepository orderItemRepository) {
        this.menuItemRepository = menuItemRepository;
        this.menuRepository = menuRepository;
        this.managerRepository = managerRepository;
        this.orderItemRepository = orderItemRepository;
    }

    public synchronized List<MenuItemResponse> displayMenu() {
        refreshLookup();
        return itemsById.values().stream().sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .map(this::toResponse).toList();
    }

    public synchronized List<MenuItemResponse> allItems() {
        return menuItemRepository.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    public List<ManagerResponse> managers() {
        return managerRepository.findAll().stream().map(manager ->
                new ManagerResponse(manager.getManagerID(), manager.getName())).toList();
    }

    public List<MenuResponse> menus() {
        return menuRepository.findAll().stream().map(menu -> new MenuResponse(menu.getMenuID())).toList();
    }

    public synchronized MenuItem create(MenuItemRequest request) {
        Menu menu = menuRepository.findById(request.menuId())
                .orElseThrow(() -> new NotFoundException("Menu " + request.menuId() + " was not found"));
        Manager manager = requireManager(request.managerId());
        MenuItem item = new MenuItem(request.name().trim(), request.description(), request.price(), menu, manager);
        item.setInitialAvailability(request.available());
        if (request.imageUrl() != null) {
            if (request.imageUrl() != null) {
                item.setImageUrl(normalizeImageUrl(request.imageUrl()));
                item.setThumbnailUrl(normalizeImageUrl(request.imageUrl()));
            }
        }
        MenuItem saved = menuItemRepository.save(item);
        refreshLookup();
        return saved;
    }

    public synchronized MenuItem update(Long id, MenuItemRequest request) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Menu item " + id + " was not found"));
        if (!item.getMenu().getMenuID().equals(request.menuId())) {
            throw new IllegalArgumentException("Menu items cannot be moved to another menu after creation");
        }
        item.update(request.name().trim(), request.description(), request.price(),
                request.available(), requireManager(request.managerId()));
        item.setImageUrl(normalizeImageUrl(request.imageUrl()));
        item.setThumbnailUrl(normalizeImageUrl(request.imageUrl()));
        MenuItem saved = menuItemRepository.save(item);
        refreshLookup();
        return saved;
    }

    public synchronized MenuItem setAvailability(Long id, MenuItemAvailabilityRequest request) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Menu item " + id + " was not found"));
        item.setAvailability(request.available(), requireManager(request.managerId()));
        MenuItem saved = menuItemRepository.save(item);
        refreshLookup();
        return saved;
    }

    public synchronized MenuItem deactivate(Long id, Long managerId) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Menu item " + id + " was not found"));
        item.deactivate(requireManager(managerId));
        MenuItem saved = menuItemRepository.save(item);
        refreshLookup();
        return saved;
    }

    public synchronized MenuItemDeleteResponse deleteOrArchive(Long id, Long managerId) {
        MenuItem item = menuItemRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Menu item " + id + " was not found"));
        requireManager(managerId);
        String name = item.getName();
        if (orderItemRepository.existsByMenuItemItemID(id)) {
            item.deactivate(requireManager(managerId));
            menuItemRepository.saveAndFlush(item);
            refreshLookup();
            return new MenuItemDeleteResponse(id, false,
                    name + " has past orders, so it was archived instead of deleted.");
        }
        menuItemRepository.delete(item);
        menuItemRepository.flush();
        refreshLookup();
        return new MenuItemDeleteResponse(id, true, name + " was deleted.");
    }

    public synchronized MenuItem findAvailableItem(Long id) {
        refreshLookup();
        MenuItem item = itemsById.get(id);
        if (item == null) throw new NotFoundException("Active, available menu item " + id + " was not found");
        return item;
    }

    public MenuItemResponse toResponse(MenuItem item) {
        return new MenuItemResponse(item.getItemID(), item.getName(), item.getDescription(), item.getPrice(),
                item.isAvailable(), item.isActive(), item.getMenu().getMenuID(),
                item.getCreatedByManager().getManagerID(),
                item.getLastModifiedByManager() == null ? null : item.getLastModifiedByManager().getManagerID(),
                item.getCategory() == null ? null : item.getCategory().getCategoryID(),
                item.getCategory() == null ? null : item.getCategory().getName(),
                item.getImageUrl(), item.getThumbnailUrl(), item.getTags(), item.getAllergens(),
                item.getPrepTimeMinutes(), item.getCalories(), item.isChefsPick(), item.isTodaysSpecial(),
                item.getSortOrder(), item.getDailyLimit(), item.getSoldTodayCount(), item.getStatus());
    }

    private Manager requireManager(Long managerId) {
        return managerRepository.findById(managerId)
                .orElseThrow(() -> new NotFoundException("Manager " + managerId + " was not found"));
    }

    private String normalizeImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) return null;
        String normalized = imageUrl.trim();
        if (normalized.startsWith("/") || normalized.startsWith("https://") || normalized.startsWith("http://")) {
            return normalized;
        }
        throw new IllegalArgumentException("Image must be a URL or an app path beginning with /");
    }

    private synchronized void refreshLookup() {
        itemsById.clear();
        menuItemRepository.findAllByActiveTrueAndAvailableTrueAndPriceGreaterThanOrderByNameAsc(BigDecimal.ZERO)
                .forEach(item -> itemsById.put(item.getItemID(), item));
    }
}
