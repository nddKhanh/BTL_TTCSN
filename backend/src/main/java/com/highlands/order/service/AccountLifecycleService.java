
package com.highlands.order.service;

import com.highlands.order.mail.MailGateway;
import com.highlands.order.model.AccountStatus;
import com.highlands.order.model.AppUser;
import com.highlands.order.model.AuthToken;
import com.highlands.order.repository.AuthTokenRepository;
import com.highlands.order.repository.RefreshSessionRepository;
import com.highlands.order.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

@Service
@Transactional
public class AccountLifecycleService {

    // Tao bo sinh token ngau nhien co do an toan cao
    private static final SecureRandom RANDOM = new SecureRandom();

    // Repository quan ly cac token xac thuc tai khoan
    private final AuthTokenRepository tokens;

    // Repository quan ly thong tin nguoi dung
    private final UserRepository users;

    // Doi tuong gui email cho nguoi dung
    private final MailGateway mail;

    // Doi tuong ma hoa mat khau
    private final PasswordEncoder encoder;

    // Repository quan ly cac phien dang nhap
    private final RefreshSessionRepository refreshSessions;

    // Khoi tao cac doi tuong can thiet cho service
    public AccountLifecycleService(
            AuthTokenRepository tokens,
            UserRepository users,
            MailGateway mail,
            PasswordEncoder encoder,
            RefreshSessionRepository refreshSessions) {

        this.tokens = tokens;
        this.users = users;
        this.mail = mail;
        this.encoder = encoder;
        this.refreshSessions = refreshSessions;
    }

    // Tao va gui token xac minh email cho nguoi dung
    public void issueVerification(AppUser user) {

        // Xoa token xac minh cu cua nguoi dung neu co
        tokens.deleteByUserIdAndPurpose(
                user.getId(),
                AuthToken.TokenPurpose.EMAIL_VERIFICATION
        );

        // Tao token moi
        String rawToken = randomToken();

        // Ma hoa token va luu vao co so du lieu
        AuthToken verificationToken = AuthToken.builder()
                .user(user)
                .purpose(AuthToken.TokenPurpose.EMAIL_VERIFICATION)
                .tokenHash(RefreshSessionService.hash(rawToken))
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();

        tokens.save(verificationToken);

        // Gui token xac minh den email nguoi dung
        String subject = "Xác minh tài khoản Mộc Nhiên";
        String content = "Mã xác minh: " + rawToken;

        mail.send(user.getEmail(), subject, content);
    }

    // Xac minh email va kich hoat tai khoan
    public void verifyEmail(String rawToken) {

        // Kiem tra token co hop le va con han su dung khong
        AuthToken verificationToken = validToken(
                rawToken,
                AuthToken.TokenPurpose.EMAIL_VERIFICATION
        );

        // Danh dau token da duoc su dung
        verificationToken.setUsedAt(LocalDateTime.now());

        // Lay thong tin nguoi dung tu token
        AppUser user = verificationToken.getUser();

        // Cap nhat trang thai xac minh email
        user.setEmailVerified(true);

        // Chuyen trang thai tai khoan sang ACTIVE
        user.setAccountStatus(AccountStatus.ACTIVE);

        // Luu thong tin nguoi dung vao co so du lieu
        users.save(user);
    }

    // Gui yeu cau dat lai mat khau qua email
    public void requestPasswordReset(String email) {

        // Tim tai khoan theo email, khong phan biet chu hoa va chu thuong
        users.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {

            // Xoa cac token dat lai mat khau cu
            tokens.deleteByUserIdAndPurpose(
                    user.getId(),
                    AuthToken.TokenPurpose.PASSWORD_RESET
            );

            // Tao token moi de dat lai mat khau
            String rawToken = randomToken();

            // Ma hoa token va luu vao co so du lieu
            AuthToken resetToken = AuthToken.builder()
                    .user(user)
                    .purpose(AuthToken.TokenPurpose.PASSWORD_RESET)
                    .tokenHash(RefreshSessionService.hash(rawToken))
                    .expiresAt(LocalDateTime.now().plusMinutes(30))
                    .build();

            tokens.save(resetToken);

            // Gui token dat lai mat khau den email
            String subject = "Đặt lại mật khẩu Mộc Nhiên";
            String content = "Mã đặt lại mật khẩu: " + rawToken;

            mail.send(user.getEmail(), subject, content);
        });
    }

    // Thay doi mat khau khi nguoi dung cung cap token hop le
    public void resetPassword(String rawToken, String newPassword) {

        // Kiem tra token dat lai mat khau
        AuthToken resetToken = validToken(
                rawToken,
                AuthToken.TokenPurpose.PASSWORD_RESET
        );

        // Danh dau token da duoc su dung
        resetToken.setUsedAt(LocalDateTime.now());

        // Lay thong tin tai khoan can thay doi mat khau
        AppUser user = resetToken.getUser();

        // Ma hoa mat khau moi truoc khi luu
        String encodedPassword = encoder.encode(newPassword);

        user.setPasswordHash(encodedPassword);

        // Cap nhat thoi gian thay doi mat khau
        user.setPasswordChangedAt(LocalDateTime.now());

        // Tim tat ca phien dang nhap chua bi thu hoi cua nguoi dung
        refreshSessions.findAllByUserIdAndRevokedAtIsNull(user.getId())
                .forEach(session -> {

                    // Thu hoi cac phien dang nhap cu
                    session.setRevokedAt(LocalDateTime.now());
                });
    }

    // Kiem tra token theo gia tri va muc dich su dung
    private AuthToken validToken(
            String rawToken,
            AuthToken.TokenPurpose purpose) {

        // Ma hoa token nhan duoc va tim trong co so du lieu
        AuthToken token = tokens.findByTokenHashAndPurpose(
                RefreshSessionService.hash(rawToken),
                purpose
        ).orElseThrow(() ->
                new IllegalArgumentException("Token không hợp lệ")
        );

        // Kiem tra token da duoc su dung hay chua
        if (token.getUsedAt() != null) {
            throw new IllegalArgumentException(
                    "Token đã hết hạn hoặc được sử dụng"
            );
        }

        // Kiem tra thoi gian het han cua token
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "Token đã hết hạn hoặc được sử dụng"
            );
        }

        return token;
    }

    // Tao chuoi token ngau nhien de xac thuc tai khoan
    private static String randomToken() {

        // Tao mang byte co do dai 32 byte
        byte[] bytes = new byte[32];

        // Sinh cac byte ngau nhien
        RANDOM.nextBytes(bytes);

        // Chuyen mang byte thanh chuoi Base64 URL-safe
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        return token;
    }
}
