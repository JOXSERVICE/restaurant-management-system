package com.restaurant.web;

import com.restaurant.dto.ApiDtos.MenuItemResponse;
import com.restaurant.service.MenuService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/menu")
public class MenuController {
    private final MenuService menuService;
    public MenuController(MenuService menuService) { this.menuService = menuService; }
    @GetMapping
    public List<MenuItemResponse> displayMenu() { return menuService.displayMenu(); }
}
