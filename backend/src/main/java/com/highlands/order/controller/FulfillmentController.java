package com.highlands.order.controller;

import com.highlands.order.application.approval.WorkflowActorResolver;
import com.highlands.order.application.fulfillment.FulfillmentApplicationService;
import com.highlands.order.domain.fulfillment.FulfillmentAction;
import com.highlands.order.dto.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders/{orderId}/fulfillment")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Validated
public class FulfillmentController {

    private final FulfillmentApplicationService fulfillmentService;
    private final WorkflowActorResolver actorResolver;

    @PostMapping("/actions/{action}")
    @Operation(summary = "Thực hiện action chuẩn bị và giao hàng")
    public ApiResponse<OrderResponse> execute(
            @PathVariable @Positive(message = "ID đơn hàng phải là số dương") Long orderId,
            @PathVariable @NotBlank(message = "Tên hành động không được để trống") String action,
            @Valid @RequestBody WorkflowActionRequest request,
            @AuthenticationPrincipal UserDetails user
    ) {
        var result = fulfillmentService.execute(
                orderId,
                FulfillmentAction.fromApiName(action),
                actorResolver.resolve(user),
                request.reason(),
                request.requestId(),
                request.expectedVersion()
        );
        return ApiResponse.success("Đã cập nhật tiến độ đơn hàng", result);
    }

    @GetMapping("/history")
    @Operation(summary = "Lấy lịch sử xử lý và giao hàng của đơn")
    public ApiResponse<List<WorkflowHistoryResponse>> history(
            @PathVariable @Positive(message = "ID đơn hàng phải là số dương") Long orderId,
            @AuthenticationPrincipal UserDetails user
    ) {
        return ApiResponse.success(fulfillmentService.history(orderId, actorResolver.resolve(user)));
    }
}