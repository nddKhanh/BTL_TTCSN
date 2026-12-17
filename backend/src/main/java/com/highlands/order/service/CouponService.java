
package com.highlands.order.service;

import com.highlands.order.dto.CouponRequest;
import com.highlands.order.dto.CouponResponse;
import com.highlands.order.dto.ValidateCouponResponse;
import com.highlands.order.exception.ResourceNotFoundException;
import com.highlands.order.model.Coupon;
import com.highlands.order.model.CouponType;
import com.highlands.order.repository.CouponRepository;

import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CouponService {

    // Repository dung de truy cap va quan ly du lieu ma giam gia
    private final CouponRepository couponRepository;

    // Khoi tao CouponService va nhan CouponRepository
    public CouponService(CouponRepository couponRepository) {
        this.couponRepository = couponRepository;
    }

    // Lay danh sach tat ca ma giam gia
    public List<CouponResponse> getAllCoupons() {

        // Lay danh sach ma giam gia va sap xep theo ngay tao giam dan
        List<Coupon> couponList = couponRepository.findAllByOrderByCreatedAtDesc();

        // Tao danh sach ket qua tra ve
        List<CouponResponse> responseList = couponList.stream()
                .map(coupon -> CouponResponse.from(coupon))
                .toList();

        return responseList;
    }

    // Tim kiem ma giam gia theo ID
    private Coupon findCoupon(Long id) {

        // Tim ma giam gia trong co so du lieu
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy mã giảm giá ID: " + id
                ));

        return coupon;
    }

    // Them ma giam gia moi
    @Transactional
    @PreAuthorize("hasAuthority('COUPON_WRITE')")
    public CouponResponse createCoupon(CouponRequest request) {

        // Lay ma giam gia tu request
        String code = request.code();

        // Loai bo khoang trang o dau va cuoi
        code = code.trim();

        // Chuyen ma giam gia thanh chu in hoa
        code = code.toUpperCase();

        // Kiem tra ma giam gia da ton tai hay chua
        boolean isExist = couponRepository.existsByCodeIgnoreCase(code);

        if (isExist) {
            throw new IllegalArgumentException(
                    "Mã giảm giá '" + code + "' đã tồn tại"
            );
        }

        // Lay loai giam gia tu request
        CouponType discountType = request.discountType();

        // Lay gia tri giam gia
        BigDecimal discountValue = request.discountValue();

        // Lay gia tri don hang toi thieu
        BigDecimal minOrderAmount = request.minOrderAmount();

        // Neu khong nhap don hang toi thieu thi mac dinh bang 0
        if (minOrderAmount == null) {
            minOrderAmount = BigDecimal.ZERO;
        }

        // Lay muc giam gia toi da
        BigDecimal maxDiscountAmount = request.maxDiscountAmount();

        // Lay trang thai hoat dong
        Boolean active = request.active();

        // Neu khong co trang thai thi mac dinh la true
        if (active == null) {
            active = true;
        }

        // Lay ngay het han cua ma giam gia
        LocalDateTime expiryDate = request.expiryDate();

        // Tao doi tuong Coupon moi
        Coupon coupon = Coupon.builder()
                .code(code)
                .discountType(discountType)
                .discountValue(discountValue)
                .minOrderAmount(minOrderAmount)
                .maxDiscountAmount(maxDiscountAmount)
                .active(active)
                .expiryDate(expiryDate)
                .build();

        // Luu ma giam gia vao co so du lieu
        Coupon savedCoupon = couponRepository.save(coupon);

        // Chuyen doi du lieu thanh CouponResponse
        CouponResponse response = CouponResponse.from(savedCoupon);

        return response;
    }

    // Cap nhat thong tin ma giam gia
    @Transactional
    @PreAuthorize("hasAuthority('COUPON_WRITE')")
    public CouponResponse updateCoupon(Long id, CouponRequest request) {

        // Tim ma giam gia can cap nhat theo ID
        Coupon coupon = findCoupon(id);

        // Lay ma giam gia moi tu request
        String code = request.code();

        // Loai bo khoang trang
        code = code.trim();

        // Chuyen ma giam gia thanh chu in hoa
        code = code.toUpperCase();

        // Kiem tra ma moi co khac ma hien tai khong
        boolean isDifferentCode = !coupon.getCode().equalsIgnoreCase(code);

        if (isDifferentCode) {

            // Kiem tra ma moi da duoc tai khoan khac su dung chua
            boolean isExist = couponRepository.existsByCodeIgnoreCase(code);

            if (isExist) {
                throw new IllegalArgumentException(
                        "Mã giảm giá '" + code + "' đã tồn tại"
                );
            }
        }

        // Cap nhat ma giam gia
        coupon.setCode(code);

        // Cap nhat loai giam gia
        CouponType discountType = request.discountType();
        coupon.setDiscountType(discountType);

        // Cap nhat gia tri giam gia
        BigDecimal discountValue = request.discountValue();
        coupon.setDiscountValue(discountValue);

        // Lay gia tri don hang toi thieu
        BigDecimal minOrderAmount = request.minOrderAmount();

        // Neu khong nhap thi mac dinh bang 0
        if (minOrderAmount == null) {
            minOrderAmount = BigDecimal.ZERO;
        }

        coupon.setMinOrderAmount(minOrderAmount);

        // Cap nhat muc giam gia toi da
        BigDecimal maxDiscountAmount = request.maxDiscountAmount();
        coupon.setMaxDiscountAmount(maxDiscountAmount);

        // Lay trang thai hoat dong moi
        Boolean active = request.active();

        // Chi cap nhat neu request co truyen trang thai
        if (active != null) {
            coupon.setActive(active);
        }

        // Cap nhat ngay het han
        LocalDateTime expiryDate = request.expiryDate();
        coupon.setExpiryDate(expiryDate);

        // Luu thong tin ma giam gia sau khi cap nhat
        Coupon updatedCoupon = couponRepository.save(coupon);

        // Chuyen doi thanh doi tuong phan hoi
        CouponResponse response = CouponResponse.from(updatedCoupon);

        return response;
    }

    // Xoa ma giam gia theo ID
    @Transactional
    @PreAuthorize("hasAuthority('COUPON_WRITE')")
    public void deleteCoupon(Long id) {

        // Tim ma giam gia can xoa
        Coupon coupon = findCoupon(id);

        // Xoa ma giam gia khoi co so du lieu
        couponRepository.delete(coupon);
    }

    // Kiem tra ma giam gia va tinh so tien duoc giam
    public ValidateCouponResponse validateAndCalculateDiscount(
            String code,
            BigDecimal subtotal) {

        // Kiem tra ma giam gia co bi trong hay khong
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException(
                    "Mã giảm giá không được để trống"
            );
        }

        // Loai bo khoang trang o dau va cuoi ma giam gia
        String normalizedCode = code.trim();

        // Tim ma giam gia theo code
        Coupon coupon = couponRepository.findByCodeIgnoreCase(normalizedCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Mã giảm giá '" + code + "' không hợp lệ"
                ));

        // Kiem tra ma giam gia co dang hoat dong khong
        boolean isActive = Boolean.TRUE.equals(coupon.getActive());

        if (!isActive) {
            throw new IllegalArgumentException(
                    "Mã giảm giá '" + code + "' đã bị tạm ngưng"
            );
        }

        // Lay ngay het han cua ma giam gia
        LocalDateTime expiryDate = coupon.getExpiryDate();

        // Neu co ngay het han thi kiem tra thoi gian hien tai
        if (expiryDate != null) {

            LocalDateTime currentTime = LocalDateTime.now();

            // Kiem tra ma giam gia da het han chua
            boolean isExpired = expiryDate.isBefore(currentTime);

            if (isExpired) {
                throw new IllegalArgumentException(
                        "Mã giảm giá '" + code + "' đã hết hạn sử dụng"
                );
            }
        }

        // Lay so tien don hang toi thieu de ap dung ma
        BigDecimal minOrderAmount = coupon.getMinOrderAmount();

        // Kiem tra tong tien don hang co dat dieu kien khong
        if (minOrderAmount != null) {

            int comparison = subtotal.compareTo(minOrderAmount);

            if (comparison < 0) {
                throw new IllegalArgumentException(
                        "Đơn hàng tối thiểu để áp dụng mã là "
                                + minOrderAmount + " VNĐ"
                );
            }
        }

        // Khoi tao so tien giam gia ban dau bang 0
        BigDecimal discount = BigDecimal.ZERO;

        // Lay loai giam gia cua ma
        CouponType discountType = coupon.getDiscountType();

        // Lay gia tri giam gia
        BigDecimal discountValue = coupon.getDiscountValue();

        // Kiem tra ma giam gia theo so tien co dinh
        if (discountType == CouponType.FIXED) {

            // So tien giam bang gia tri da quy dinh
            discount = discountValue;
        }

        // Kiem tra ma giam gia theo phan tram
        else if (discountType == CouponType.PERCENT) {

            // Tinh tong tien nhan voi phan tram giam gia
            BigDecimal multipliedAmount = subtotal.multiply(discountValue);

            // Chuyen gia tri 100 sang kieu BigDecimal
            BigDecimal hundred = BigDecimal.valueOf(100);

            // Chia cho 100 de tinh so tien duoc giam
            discount = multipliedAmount.divide(
                    hundred,
                    2,
                    RoundingMode.HALF_UP
            );

            // Lay muc giam gia toi da
            BigDecimal maxDiscountAmount = coupon.getMaxDiscountAmount();

            // Kiem tra co quy dinh muc giam gia toi da khong
            if (maxDiscountAmount != null) {

                // So sanh tien giam voi muc giam toi da
                int comparison = discount.compareTo(maxDiscountAmount);

                if (comparison > 0) {

                    // Neu vuot qua thi lay muc giam toi da
                    discount = maxDiscountAmount;
                }
            }
        }

        // So sanh tien giam gia voi tong tien don hang
        int discountComparison = discount.compareTo(subtotal);

        // Neu tien giam lon hon tong tien thi chi giam toi da bang tong tien
        if (discountComparison > 0) {
            discount = subtotal;
        }

        // Tao ket qua tra ve sau khi kiem tra ma giam gia
        ValidateCouponResponse response = new ValidateCouponResponse(
                coupon.getCode(),
                discount,
                "Áp dụng mã giảm giá thành công"
        );

        return response;
    }
}
