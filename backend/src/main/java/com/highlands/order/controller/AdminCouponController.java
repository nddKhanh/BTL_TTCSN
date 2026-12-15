package com.highlands.order.controller;

import com.highlands.order.dto.ApiResponse;
import com.highlands.order.dto.CouponRequest;
import com.highlands.order.dto.CouponResponse;
import com.highlands.order.service.CouponService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/coupons")
public class AdminCouponController {

    private final CouponService service;

    public AdminCouponController(CouponService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<CouponResponse>>> fetchAll() {
        List<CouponResponse> coupons = service.getAllCoupons();
        return ResponseEntity.ok(ApiResponse.success(coupons));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CouponResponse>> add(@Valid @RequestBody CouponRequest payload) {
        CouponResponse result = service.createCoupon(payload);
        ApiResponse<CouponResponse> body = ApiResponse.success("Tạo mã giảm giá thành công", result);
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<CouponResponse>> edit(
            @PathVariable("id") Long couponId,
            @Valid @RequestBody CouponRequest payload) {
        CouponResponse result = service.updateCoupon(couponId, payload);
        ApiResponse<CouponResponse> body = ApiResponse.success("Cập nhật mã giảm giá thành công", result);
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> remove(@PathVariable("id") Long couponId) {
        service.deleteCoupon(couponId);
        return ResponseEntity.noContent().build();
    }
}