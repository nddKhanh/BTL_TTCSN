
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

    // Bộ sinh token ngẫu nhiên có độ an toàn cao
    private static final SecureRandom RANDOM = new SecureRandom();

    // Các repository và service cần thiết
    private final AuthTokenRepository tokens;
    private final UserRepository users;
    private final MailGateway mail;
    private final PasswordEncoder encoder;
    private final RefreshSessionRepository refreshSessions;

    // Constructor injection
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

    // Tạo và gửi token xác minh email
    public void issueVerification(AppUser user) {

        // Xóa token xác minh cũ của người dùng
        tokens.deleteByUserIdAndPurpose(
                user.getId(),
                AuthToken.TokenPurpose.EMAIL_VERIFICATION
        );

        // Tạo token mới
        String rawToken = randomToken();

        // Mã hóa token và lưu vào cơ sở dữ liệu
        AuthToken verificationToken = AuthToken.builder()
                .user(user)
                .purpose(AuthToken.TokenPurpose.EMAIL_VERIFICATION)
                .tokenHash(RefreshSessionService.hash(rawToken))
                .expiresAt(LocalDateTime.now().plusHours(24))
                .build();

        tokens.save(verificationToken);

        // Gửi token xác minh đến email người dùng
        String subject = "Xác minh tài khoản Mộc Nhiên";
        String content = "Mã xác minh: " + rawToken;

        mail.send(user.getEmail(), subject, content);
    }

    // Xác minh email và kích hoạt tài khoản
    public void verifyEmail(String rawToken) {

        // Kiểm tra token có hợp lệ và còn hạn sử dụng
        AuthToken verificationToken = validToken(
                rawToken,
                AuthToken.TokenPurpose.EMAIL_VERIFICATION
        );

        // Đánh dấu token đã được sử dụng
        verificationToken.setUsedAt(LocalDateTime.now());

        // Lấy thông tin người dùng từ token
        AppUser user = verificationToken.getUser();

        // Cập nhật trạng thái xác minh email
        user.setEmailVerified(true);

        // Kích hoạt tài khoản
        user.setAccountStatus(AccountStatus.ACTIVE);

        // Lưu thông tin người dùng
        users.save(user);
    }

    // Gửi yêu cầu đặt lại mật khẩu qua email
    public void requestPasswordReset(String email) {

        // Tìm tài khoản theo email, không phân biệt chữ hoa và chữ thường
        users.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {

            // Xóa các token đặt lại mật khẩu cũ
            tokens.deleteByUserIdAndPurpose(
                    user.getId(),
                    AuthToken.TokenPurpose.PASSWORD_RESET
            );

            // Tạo token mới để đặt lại mật khẩu
            String rawToken = randomToken();

            // Mã hóa token và lưu vào cơ sở dữ liệu
            AuthToken resetToken = AuthToken.builder()
                    .user(user)
                    .purpose(AuthToken.TokenPurpose.PASSWORD_RESET)
                    .tokenHash(RefreshSessionService.hash(rawToken))
                    .expiresAt(LocalDateTime.now().plusMinutes(30))
                    .build();

            tokens.save(resetToken);

            // Gửi token đặt lại mật khẩu đến email
            String subject = "Đặt lại mật khẩu Mộc Nhiên";
            String content = "Mã đặt lại mật khẩu: " + rawToken;

            mail.send(user.getEmail(), subject, content);
        });
    }

    // Thay đổi mật khẩu khi người dùng cung cấp token hợp lệ
    public void resetPassword(String rawToken, String newPassword) {

        // Kiểm tra token đặt lại mật khẩu
        AuthToken resetToken = validToken(
                rawToken,
                AuthToken.TokenPurpose.PASSWORD_RESET
        );

        // Đánh dấu token đã được sử dụng
        resetToken.setUsedAt(LocalDateTime.now());

        // Lấy thông tin tài khoản cần thay đổi mật khẩu
        AppUser user = resetToken.getUser();

        // Mã hóa mật khẩu mới trước khi lưu
        String encodedPassword = encoder.encode(newPassword);

        user.setPasswordHash(encodedPassword);

        // Cập nhật thời gian thay đổi mật khẩu
        user.setPasswordChangedAt(LocalDateTime.now());

        // Tìm tất cả phiên đăng nhập chưa bị thu hồi
        refreshSessions.findAllByUserIdAndRevokedAtIsNull(user.getId())
                .forEach(session -> {

                    // Thu hồi các phiên đăng nhập cũ
                    session.setRevokedAt(LocalDateTime.now());
                });
    }

    // Kiểm tra token theo giá trị và mục đích sử dụng
    private AuthToken validToken(
            String rawToken,
            AuthToken.TokenPurpose purpose) {

        // Mã hóa token nhận được và tìm trong cơ sở dữ liệu
        AuthToken token = tokens.findByTokenHashAndPurpose(
                RefreshSessionService.hash(rawToken),
                purpose
        ).orElseThrow(() ->
                new IllegalArgumentException("Token không hợp lệ")
        );

        // Kiểm tra token đã được sử dụng hay chưa
        if (token.getUsedAt() != null) {
            throw new IllegalArgumentException(
                    "Token đã hết hạn hoặc được sử dụng"
            );
        }

        // Kiểm tra thời gian hết hạn của token
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException(
                    "Token đã hết hạn hoặc được sử dụng"
            );
        }

        return token;
    }

    // Tạo chuỗi token ngẫu nhiên để xác thực tài khoản
    private static String randomToken() {

        // Tạo mảng byte có độ dài 32 byte
        byte[] bytes = new byte[32];

        // Sinh các byte ngẫu nhiên
        RANDOM.nextBytes(bytes);

        // Chuyển mảng byte thành chuỗi Base64 URL-safe
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);

        return token;
    }
}
