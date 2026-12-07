package com.restaurant.web;

import com.restaurant.dto.ApiDtos.ManagerResponse;
import com.restaurant.dto.ApiDtos.MenuResponse;
import com.restaurant.service.MenuService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ManagerDirectoryController {
    private final MenuService menuService;

    public ManagerDirectoryController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/managers")
    public List<ManagerResponse> managers() { return menuService.managers(); }

    @GetMapping("/menus")
    public List<MenuResponse> menus() { return menuService.menus(); }
}
