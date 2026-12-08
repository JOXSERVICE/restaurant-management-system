package com.restaurant.web;

import com.restaurant.dto.ApiDtos.MenuItemResponse;
import com.restaurant.dto.ApiDtos.MenuItemRequest;
import com.restaurant.dto.ApiDtos.MenuItemAvailabilityRequest;
import com.restaurant.dto.ApiDtos.MenuItemDeleteResponse;
import com.restaurant.dto.ApiDtos.MenuImageUploadResponse;
import com.restaurant.service.MenuImageStorageService;
import com.restaurant.service.MenuService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/menu")
public class MenuController {
    private final MenuService menuService;
    private final MenuImageStorageService menuImageStorageService;

    public MenuController(MenuService menuService, MenuImageStorageService menuImageStorageService) {
        this.menuService = menuService;
        this.menuImageStorageService = menuImageStorageService;
    }

    @GetMapping
    public List<MenuItemResponse> displayMenu() { return menuService.displayMenu(); }

    @GetMapping("/items")
    public List<MenuItemResponse> allItems() { return menuService.allItems(); }

    @PostMapping(value = "/upload-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MenuImageUploadResponse uploadImage(@RequestParam("file") MultipartFile file) {
        return new MenuImageUploadResponse(menuImageStorageService.store(file));
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public MenuItemResponse create(@Valid @RequestBody MenuItemRequest request) {
        return menuService.toResponse(menuService.create(request));
    }

    @PutMapping("/items/{id}")
    public MenuItemResponse update(@PathVariable Long id, @Valid @RequestBody MenuItemRequest request) {
        return menuService.toResponse(menuService.update(id, request));
    }

    @PatchMapping("/items/{id}/availability")
    public MenuItemResponse setAvailability(@PathVariable Long id,
                                            @Valid @RequestBody MenuItemAvailabilityRequest request) {
        return menuService.toResponse(menuService.setAvailability(id, request));
    }

    @DeleteMapping("/items/{id}")
    public MenuItemResponse deactivate(@PathVariable Long id, @RequestParam Long managerId) {
        return menuService.toResponse(menuService.deactivate(id, managerId));
    }

    @DeleteMapping("/{id}")
    public MenuItemDeleteResponse deleteOrArchive(@PathVariable Long id, @RequestParam Long managerId) {
        return menuService.deleteOrArchive(id, managerId);
    }
}
