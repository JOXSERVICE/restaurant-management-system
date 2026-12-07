package com.restaurant.web;

import com.restaurant.dto.ApiDtos.ChefResponse;
import com.restaurant.repository.ChefRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/chefs")
public class ChefDirectoryController {
    private final ChefRepository chefRepository;

    public ChefDirectoryController(ChefRepository chefRepository) {
        this.chefRepository = chefRepository;
    }

    @GetMapping
    public List<ChefResponse> chefs() {
        return chefRepository.findAll().stream()
                .map(chef -> new ChefResponse(chef.getChefID(), chef.getName())).toList();
    }
}
