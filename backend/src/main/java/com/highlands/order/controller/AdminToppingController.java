package com.highlands.order.controller;

import com.highlands.order.dto.ApiResponse;
import com.highlands.order.dto.ToppingRequest;
import com.highlands.order.dto.ToppingResponse;
import com.highlands.order.service.ToppingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/toppings")
@RequiredArgsConstructor
@Validated
public class AdminToppingController {

    private final ToppingService toppingService;

    @GetMapping
    public ApiResponse<List<ToppingResponse>> getAll() {
        return ApiResponse.success(toppingService.getAllToppings());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ToppingResponse> create(@Valid @RequestBody ToppingRequest request) {
        return ApiResponse.success("Tạo topping thành công", toppingService.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ToppingResponse> update(
            @PathVariable @Positive(message = "ID topping phải là số dương") Long id,
            @Valid @RequestBody ToppingRequest request) {
        return ApiResponse.success("Cập nhật topping thành công", toppingService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable @Positive(message = "ID topping phải là số dương") Long id) {
        toppingService.delete(id);
    }
}