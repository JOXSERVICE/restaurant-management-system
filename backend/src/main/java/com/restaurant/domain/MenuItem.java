package com.restaurant.domain;

import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

@Entity
public class MenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long itemID;

    @NotBlank
    private String name;

    @Column(length = 1000)
    private String description;

    @DecimalMin("0.01")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "is_available")
    private Boolean available = true;

    @Column(name = "is_active")
    private Boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "menu_id")
    private Menu menu;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_manager_id")
    private Manager createdByManager;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_modified_by_manager_id")
    private Manager lastModifiedByManager;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "image_url")
    private String imageUrl;

    @Column(name = "thumbnail_url")
    private String thumbnailUrl;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "menu_item_tags", joinColumns = @JoinColumn(name = "item_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "tag")
    private Set<MenuItemTag> tags = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "menu_item_allergens", joinColumns = @JoinColumn(name = "item_id"))
    @Column(name = "allergen")
    private Set<String> allergens = new HashSet<>();

    private Integer prepTimeMinutes;
    private Integer calories;
    private boolean chefsPick;
    private boolean todaysSpecial;
    private LocalDateTime featuredFrom;
    private LocalDateTime featuredUntil;
    private int sortOrder;
    private Integer dailyLimit;
    private int soldTodayCount;
    private LocalTime availableFromTime;
    private LocalTime availableToTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MenuItemStatus status = MenuItemStatus.ACTIVE;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected MenuItem() {}

    public MenuItem(String name, String description, BigDecimal price, Menu menu, Manager manager) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.menu = menu;
        this.createdByManager = manager;
    }

    public Long getItemID() { return itemID; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public boolean isAvailable() { return Boolean.TRUE.equals(available); }
    public boolean isActive() { return Boolean.TRUE.equals(active); }
    public Category getCategory() { return category; }
    public String getImageUrl() { return imageUrl; }
    public String getThumbnailUrl() { return thumbnailUrl; }
    public Set<MenuItemTag> getTags() { return tags; }
    public Set<String> getAllergens() { return allergens; }
    public Integer getPrepTimeMinutes() { return prepTimeMinutes; }
    public Integer getCalories() { return calories; }
    public boolean isChefsPick() { return chefsPick; }
    public boolean isTodaysSpecial() { return todaysSpecial; }
    public LocalDateTime getFeaturedFrom() { return featuredFrom; }
    public LocalDateTime getFeaturedUntil() { return featuredUntil; }
    public int getSortOrder() { return sortOrder; }
    public Integer getDailyLimit() { return dailyLimit; }
    public int getSoldTodayCount() { return soldTodayCount; }
    public LocalTime getAvailableFromTime() { return availableFromTime; }
    public LocalTime getAvailableToTime() { return availableToTime; }
    public MenuItemStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Menu getMenu() { return menu; }
    public Manager getCreatedByManager() { return createdByManager; }
    public Manager getLastModifiedByManager() { return lastModifiedByManager; }
    public void setMenu(Menu menu) { this.menu = menu; }
    public void setCategory(Category category) { this.category = category; updatedAt = LocalDateTime.now(); }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; updatedAt = LocalDateTime.now(); }
    public void setThumbnailUrl(String thumbnailUrl) { this.thumbnailUrl = thumbnailUrl; updatedAt = LocalDateTime.now(); }
    public void setTags(Set<MenuItemTag> tags) { this.tags = tags == null ? new HashSet<>() : new HashSet<>(tags); updatedAt = LocalDateTime.now(); }
    public void setAllergens(Set<String> allergens) { this.allergens = allergens == null ? new HashSet<>() : new HashSet<>(allergens); updatedAt = LocalDateTime.now(); }
    public void setPrepTimeMinutes(Integer prepTimeMinutes) { this.prepTimeMinutes = prepTimeMinutes; }
    public void setCalories(Integer calories) { this.calories = calories; }
    public void setChefsPick(boolean chefsPick) { this.chefsPick = chefsPick; }
    public void setTodaysSpecial(boolean todaysSpecial) { this.todaysSpecial = todaysSpecial; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public void setDailyLimit(Integer dailyLimit) { this.dailyLimit = dailyLimit; }
    public void setAvailableFromTime(LocalTime availableFromTime) { this.availableFromTime = availableFromTime; }
    public void setAvailableToTime(LocalTime availableToTime) { this.availableToTime = availableToTime; }
    public void setStatus(MenuItemStatus status) { this.status = status; this.active = status == MenuItemStatus.ACTIVE; updatedAt = LocalDateTime.now(); }

    public void update(String name, String description, BigDecimal price, boolean available, Manager manager) {
        this.name = name;
        this.description = description;
        this.price = price;
        this.available = available;
        this.lastModifiedByManager = manager;
    }

    public void setInitialAvailability(boolean available) { this.available = available; }

    public void backfillLegacyOwnerAndAvailability(Manager defaultManager) {
        if (createdByManager == null) createdByManager = defaultManager;
        if (available == null) available = true;
        if (active == null) active = true;
    }

    public void setAvailability(boolean available, Manager manager) {
        this.available = available;
        this.lastModifiedByManager = manager;
    }

    public void deactivate(Manager manager) {
        this.active = false;
        this.available = false;
        this.lastModifiedByManager = manager;
    }
}
