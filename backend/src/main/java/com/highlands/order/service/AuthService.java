
package com.highlands.order.service;

import com.highlands.order.config.AccountSecurityProperties;
import com.highlands.order.dto.*;
import com.highlands.order.model.*;
import com.highlands.order.repository.UserRepository;
import com.highlands.order.security.JwtService;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional(readOnly = true)
public class AuthService {

    // Các repository và service cần thiết
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RefreshSessionService refreshSessions;
    private final AccountSecurityProperties securityProperties;
    private final AccountLifecycleService lifecycle;
    private final ApplicationEventPublisher events;

    // Constructor injection
    public AuthService(
            UserRepository users,
            PasswordEncoder encoder,
            JwtService jwt,
            RefreshSessionService refreshSessions,
            AccountSecurityProperties securityProperties,
            AccountLifecycleService lifecycle,
            ApplicationEventPublisher events) {

        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.refreshSessions = refreshSessions;
        this.securityProperties = securityProperties;
        this.lifecycle = lifecycle;
        this.events = events;
    }

    // Đăng ký tài khoản mới
    @Transactional
    public AuthResponse register(RegisterRequest request) {

        // Chuẩn hóa email
        String email = request.email().trim().toLowerCase();

        // Kiểm tra email đã tồn tại hay chưa
        if (users.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Email đã được sử dụng");
        }

        // Tạo và lưu tài khoản mới
        AppUser user = users.save(
                AppUser.builder()
                        .fullName(request.fullName().trim())
                        .email(email)
                        .phone(request.phone())
                        .passwordHash(encoder.encode(request.password()))
                        .role(Role.CUSTOMER)
                        .accountStatus(AccountStatus.PENDING_VERIFICATION)
                        .emailVerified(false)
                        .build()
        );

        // Gửi email xác minh tài khoản
        lifecycle.issueVerification(user);

        return response(user);
    }

    // Đăng nhập và tạo JWT
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public AuthResponse login(LoginRequest request) {

        // Xác thực thông tin đăng nhập
        AppUser user = authenticate(request);

        return response(user);
    }

    // Đăng nhập và tạo phiên đăng nhập
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public RefreshSessionService.TokenPair loginSession(
            LoginRequest request,
            String ipAddress,
            String userAgent) {

        // Xác thực thông tin đăng nhập
        AppUser user = authenticate(request);

        // Tạo access token và refresh token
        RefreshSessionService.TokenPair tokens = refreshSessions.issue(user);

        // Phát sự kiện đăng nhập thành công
        events.publishEvent(
                new SuccessfulLoginEvent(
                        user.getEmail(),
                        LocalDateTime.now(),
                        ipAddress,
                        userAgent
                )
        );

        return tokens;
    }

    // Kiểm tra thông tin đăng nhập của người dùng
    private AppUser authenticate(LoginRequest request) {

        // Tìm tài khoản theo email
        AppUser user = users.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(this::invalidCredentials);

        LocalDateTime now = LocalDateTime.now();

        // Kiểm tra tài khoản bị vô hiệu hóa hoặc chưa xác minh email
        if (user.getAccountStatus() == AccountStatus.DISABLED
                || user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            throw invalidCredentials();
        }

        // Kiểm tra tài khoản còn trong thời gian bị khóa hay không
        if (user.getLockedUntil() != null
                && user.getLockedUntil().isAfter(now)) {
            throw invalidCredentials();
        }

        // Kiểm tra mật khẩu
        if (!encoder.matches(request.password(), user.getPasswordHash())) {

            // Tăng số lần đăng nhập thất bại
            int failures = user.getFailedLoginCount() + 1;
            user.setFailedLoginCount(failures);

            // Khóa tài khoản nếu vượt quá số lần đăng nhập thất bại cho phép
            if (failures >= securityProperties.maxFailures()) {
                user.setAccountStatus(AccountStatus.LOCKED);
                user.setLockedUntil(
                        now.plusMinutes(securityProperties.lockMinutes())
                );
            }

            throw invalidCredentials();
        }

        // Đăng nhập thành công: đặt lại số lần thất bại
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);

        // Cập nhật trạng thái tài khoản
        user.setAccountStatus(AccountStatus.ACTIVE);

        return user;
    }

    // Lấy thông tin tài khoản hiện tại
    @PreAuthorize("hasAuthority('PROFILE_READ')")
    public UserResponse me(String email) {

        return UserResponse.from(findByEmail(email));
    }

    // Gửi lại email xác minh tài khoản
    @Transactional
    public void resendVerification(String email) {

        users.findByEmailIgnoreCase(email.trim())
                .filter(user -> !user.isEmailVerified())
                .ifPresent(lifecycle::issueVerification);
    }

    // Cập nhật thông tin cá nhân
    @Transactional
    @PreAuthorize("hasAuthority('PROFILE_WRITE')")
    public UserResponse updateProfile(
            String email,
            UpdateProfileRequest request) {

        AppUser user = findByEmail(email);

        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());

        return UserResponse.from(user);
    }

    // Tìm người dùng theo email
    private AppUser findByEmail(String email) {

        return users.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("Không tìm thấy người dùng")
                );
    }

    // Tạo phản hồi đăng nhập kèm JWT và thông tin người dùng
    private AuthResponse response(AppUser user) {

        return new AuthResponse(
                jwt.createToken(user),
                UserResponse.from(user)
        );
    }

    // Tạo ngoại lệ khi thông tin đăng nhập không hợp lệ
    private BadCredentialsException invalidCredentials() {

        return new BadCredentialsException(
                "Email hoặc mật khẩu không đúng"
        );
    }
}
