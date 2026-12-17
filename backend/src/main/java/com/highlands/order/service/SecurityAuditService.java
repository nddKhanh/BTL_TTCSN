
package com.highlands.order.service;

import com.highlands.order.model.SecurityAuditEvent;
import com.highlands.order.repository.SecurityAuditEventRepository;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class SecurityAuditService {

    private final SecurityAuditEventRepository events;

    // Khoi tao repository su kien bao mat
    public SecurityAuditService(SecurityAuditEventRepository events) {
        this.events = events;
    }

    // Tim kiem danh sach su kien bao mat
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public List<AuditView> search(
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to) {

        // Goi ham phan trang voi trang dau tien va toi da 100 ket qua
        Page<AuditView> resultPage = searchPage(
                eventType,
                result,
                from,
                to,
                0,
                100
        );

        // Lay danh sach ket qua tu trang
        List<AuditView> auditList = resultPage.getContent();

        return auditList;
    }

    // Tim kiem su kien bao mat co phan trang
    @PreAuthorize("hasAuthority('REPORT_READ')")
    public Page<AuditView> searchPage(
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size) {

        // Kiem tra thong tin phan trang
        boolean invalidPage = page < 0;
        boolean invalidSize = size < 1 || size > 100;

        if (invalidPage || invalidSize) {
            throw new IllegalArgumentException("Phân trang không hợp lệ");
        }

        // Kiem tra khoang thoi gian tim kiem
        if (from != null && to != null) {

            boolean invalidTimeRange = from.isAfter(to);

            if (invalidTimeRange) {
                throw new IllegalArgumentException(
                        "Thời gian bắt đầu không được sau thời gian kết thúc"
                );
            }
        }

        // Tao dieu kien loc ban dau, mac dinh chap nhan tat ca su kien
        Specification<SecurityAuditEvent> filter =
                (root, query, cb) -> cb.conjunction();

        // Loc theo loai su kien neu co gia tri
        if (eventType != null && !eventType.isBlank()) {

            String normalizedEventType = eventType.trim().toUpperCase();

            Specification<SecurityAuditEvent> eventTypeFilter =
                    (root, query, cb) ->
                            cb.equal(root.get("eventType"), normalizedEventType);

            filter = filter.and(eventTypeFilter);
        }

        // Loc theo ket qua su kien neu co gia tri
        if (result != null && !result.isBlank()) {

            String normalizedResult = result.trim().toUpperCase();

            Specification<SecurityAuditEvent> resultFilter =
                    (root, query, cb) ->
                            cb.equal(root.get("result"), normalizedResult);

            filter = filter.and(resultFilter);
        }

        // Loc cac su kien xay ra tu thoi diem bat dau
        if (from != null) {

            Specification<SecurityAuditEvent> fromFilter =
                    (root, query, cb) ->
                            cb.greaterThanOrEqualTo(
                                    root.get("occurredAt"),
                                    from
                            );

            filter = filter.and(fromFilter);
        }

        // Loc cac su kien xay ra truoc hoac tai thoi diem ket thuc
        if (to != null) {

            Specification<SecurityAuditEvent> toFilter =
                    (root, query, cb) ->
                            cb.lessThanOrEqualTo(
                                    root.get("occurredAt"),
                                    to
                            );

            filter = filter.and(toFilter);
        }

        // Sap xep theo thoi gian giam dan, neu trung thi sap xep theo ID giam dan
        Sort sortOrder = Sort.by(
                Sort.Direction.DESC,
                "occurredAt",
                "id"
        );

        // Tao thong tin phan trang va sap xep
        PageRequest pageRequest = PageRequest.of(
                page,
                size,
                sortOrder
        );

        // Truy van database theo dieu kien loc va phan trang
        Page<SecurityAuditEvent> eventPage = events.findAll(
                filter,
                pageRequest
        );

        // Chuyen tung su kien thanh AuditView va an thong tin nhay cam
        Page<AuditView> auditViewPage = eventPage.map(
                SecurityAuditService::sanitize
        );

        return auditViewPage;
    }

    // Chuyen doi su kien bao mat thanh du lieu hien thi an toan
    static AuditView sanitize(SecurityAuditEvent event) {

        // Lay ID cua su kien
        Long id = event.getId();

        // Lay loai su kien
        String eventType = event.getEventType();

        // Lay ket qua su kien
        String result = event.getResult();

        // An mot phan dia chi email
        String actorEmail = maskEmail(event.getActorEmail());

        // An mot phan dia chi IP
        String ipAddress = maskIp(event.getIpAddress());

        // Rut gon thong tin thiet bi toi da 80 ky tu
        String device = compact(event.getUserAgent(), 80);

        // Lay chi tiet su kien
        String details = event.getDetails();

        // Lay thoi gian xay ra su kien
        LocalDateTime occurredAt = event.getOccurredAt();

        // Tao doi tuong AuditView de tra ve
        AuditView auditView = new AuditView(
                id,
                eventType,
                result,
                actorEmail,
                ipAddress,
                device,
                details,
                occurredAt
        );

        return auditView;
    }

    // An mot phan dia chi email
    private static String maskEmail(String email) {

        // Neu email rong hoac khong co ky tu @ thi tra ve chu an
        if (email == null || !email.contains("@")) {
            return "ẩn";
        }

        // Tim vi tri ky tu @
        int at = email.indexOf('@');

        // Lay toi da 2 ky tu dau tien cua email
        int visibleLength = Math.min(2, at);

        String visiblePart = email.substring(0, visibleLength);

        // Thay phan con lai truoc @ bang cac dau sao
        String hiddenPart = "***";

        // Lay phan email tu ky tu @ tro ve sau
        String domainPart = email.substring(at);

        // Ghep cac phan thanh email da an
        String maskedEmail = visiblePart + hiddenPart + domainPart;

        return maskedEmail;
    }

    // An mot phan dia chi IP
    private static String maskIp(String ip) {

        // Neu dia chi IP khong ton tai thi tra ve chu an
        if (ip == null) {
            return "ẩn";
        }

        // Tach dia chi IP thanh cac phan dua tren dau cham
        String[] parts = ip.split("\\.");

        // Neu co dung 4 phan thi an 2 phan cuoi
        if (parts.length == 4) {

            String firstPart = parts[0];
            String secondPart = parts[1];

            String maskedIp = firstPart + "."
                    + secondPart + ".x.x";

            return maskedIp;
        }

        // Neu khong dung dinh dang tren thi tra ve chu an
        return "ẩn";
    }

    // Rut gon mot chuoi theo so ky tu toi da
    private static String compact(String value, int max) {

        // Neu chuoi khong ton tai thi tra ve null
        if (value == null) {
            return null;
        }

        // Xac dinh do dai chuoi can lay
        int length = Math.min(value.length(), max);

        // Cat chuoi theo do dai da xac dinh
        String compactValue = value.substring(0, length);

        return compactValue;
    }

    // Doi tuong chua thong tin su kien bao mat de hien thi
    public record AuditView(
            Long id,
            String eventType,
            String result,
            String actorEmail,
            String ipAddress,
            String device,
            String details,
            LocalDateTime occurredAt
    ) {
    }
}
