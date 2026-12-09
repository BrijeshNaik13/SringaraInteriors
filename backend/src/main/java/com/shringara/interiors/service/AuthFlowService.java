package com.shringara.interiors.service;

import com.shringara.interiors.dto.*;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.MailSender;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class AuthFlowService {
    private static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final UserRepository users;
    private final AuthChallengeRepository challenges;
    private final JwtTokenRepository jwtTokens;
    private final org.springframework.security.crypto.password.PasswordEncoder passwords;
    private final MailSender mailSender;
    private static final HttpClient EMAIL_API_CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static final ObjectMapper JSON = new ObjectMapper();
    @Value("${app.mail.from:no-reply@shringara.local}") private String from;
    @Value("${app.mail.resend.api-key:}") private String resendApiKey = "";
    @Value("${app.auth.otp-expiry-minutes:10}") private long otpMinutes;
    @Value("${app.auth.reset-expiry-minutes:10}") private long resetMinutes;
    @Value("${app.auth.resend-cooldown-seconds:60}") private long cooldownSeconds;

    public AuthFlowService(UserRepository users, AuthChallengeRepository challenges, JwtTokenRepository jwtTokens,
            org.springframework.security.crypto.password.PasswordEncoder passwords, MailSender mailSender) {
        this.users=users; this.challenges=challenges; this.jwtTokens=jwtTokens; this.passwords=passwords; this.mailSender=mailSender;
    }

    @Transactional
    public RegistrationResponse register(RegisterRequest req) {
        String username=req.username().trim(), email=normalize(req.email());
        if(users.existsByEmailIgnoreCase(email)||users.existsByUsernameIgnoreCase(username))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"An account already exists for that username or email.");
        User user=new User(username,email,passwords.encode(req.password())); user.setAccountStatus(AccountStatus.INACTIVE); users.save(user);
        issueOtp(user, AuthChallenge.Purpose.EMAIL_VERIFICATION, "Verify your Shringara Interiors account",
                "Welcome to Shringara Interiors.\n\nYour verification code is:\n%s\n\nThis code expires in %d minutes.\n\nIf you did not create this account, you can safely ignore this email.");
        return new RegistrationResponse("Verification code sent to your email.", new AuthResponse.AccountView(user.getId(),username,email,user.getRole().name()));
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public String verifyEmail(OtpRequest req) {
        User user=users.findByEmailIgnoreCase(normalize(req.email())).orElseThrow(this::invalidOtp);
        if(user.getAccountStatus()==AccountStatus.ACTIVE) throw invalidOtp();
        AuthChallenge c=activeOtp(user,AuthChallenge.Purpose.EMAIL_VERIFICATION,req.otp());
        c.markUsed(Instant.now()); user.setAccountStatus(AccountStatus.ACTIVE);
        return "Email verified successfully. Please log in.";
    }

    @Transactional
    public String resendEmail(EmailRequest req) {
        User user=users.findByEmailIgnoreCase(normalize(req.email())).orElseThrow(this::invalidOtp);
        if(user.getAccountStatus()==AccountStatus.ACTIVE) return "Email is already verified.";
        issueOtp(user,AuthChallenge.Purpose.EMAIL_VERIFICATION,"Verify your Shringara Interiors account",
                "Welcome to Shringara Interiors.\n\nYour verification code is:\n%s\n\nThis code expires in %d minutes.\n\nIf you did not create this account, you can safely ignore this email.");
        return "Verification code sent to your email.";
    }

    @Transactional
    public String forgot(EmailRequest req) {
        users.findByEmailIgnoreCase(normalize(req.email())).filter(u->u.getAccountStatus()==AccountStatus.ACTIVE).ifPresent(user->{
            try { issueOtp(user,AuthChallenge.Purpose.PASSWORD_RESET,"Reset your Shringara Interiors password",
                    "We received a request to reset your password.\n\nYour verification code is:\n%s\n\nThis code expires in %d minutes.\n\nIf you did not request a password reset, you can safely ignore this email."); }
            catch (RuntimeException ex) {
                org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
                org.slf4j.LoggerFactory.getLogger(AuthFlowService.class).warn("Unable to send authentication email.");
            }
        });
        return "If an account exists for this email, a verification code has been sent.";
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public String verifyResetOtp(OtpRequest req) {
        User user=users.findByEmailIgnoreCase(normalize(req.email())).orElseThrow(this::invalidOtp);
        AuthChallenge c=activeOtp(user,AuthChallenge.Purpose.PASSWORD_RESET,req.otp()); c.markUsed(Instant.now());
        String token=randomToken(32); challenges.save(new AuthChallenge(user,sha256(token),AuthChallenge.Purpose.RESET_AUTH,Instant.now().plusSeconds(resetMinutes*60)));
        return token;
    }

    @Transactional
    public String resetPassword(ResetPasswordRequest req) {
        AuthChallenge c=challenges.findByTokenHashAndPurposeAndUsedAtIsNull(sha256(req.resetToken()),AuthChallenge.Purpose.RESET_AUTH)
                .filter(x->x.getExpiresAt().isAfter(Instant.now())).orElseThrow(()->new ResponseStatusException(HttpStatus.BAD_REQUEST,"Reset authorization is invalid or expired."));
        User user=c.getUser(); user.setPasswordHash(passwords.encode(req.password())); c.markUsed(Instant.now());
        // Revoke all sessions issued before the password change.
        jwtTokens.revokeAllForUser(user.getId(),Instant.now());
        return "Password reset successfully.";
    }

    private AuthChallenge activeOtp(User user,AuthChallenge.Purpose purpose,String otp) {
        AuthChallenge c=challenges.findFirstByUser_IdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(user.getId(),purpose).orElseThrow(this::invalidOtp);
        if(c.getAttemptCount()>=MAX_ATTEMPTS) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Too many verification attempts. Please request a new code.");
        if(!c.getExpiresAt().isAfter(Instant.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"OTP expired. Please request a new verification code.");
        if(!passwords.matches(otp,c.getTokenHash())) { c.incrementAttempts(); throw invalidOtp(); }
        return c;
    }
    private void issueOtp(User user,AuthChallenge.Purpose purpose,String subject,String body) {
        challenges.findFirstByUser_IdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(user.getId(),purpose).ifPresent(old->{
            if(old.getCreatedAt()!=null && old.getCreatedAt().plusSeconds(cooldownSeconds).isAfter(Instant.now()))
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Resend available after 60 seconds.");
            old.markUsed(Instant.now());
        });
        String otp=String.format(Locale.ROOT,"%06d",RANDOM.nextInt(1_000_000));
        challenges.save(new AuthChallenge(user,passwords.encode(otp),purpose,Instant.now().plusSeconds(otpMinutes*60)));
        SimpleMailMessage mail=new SimpleMailMessage(); mail.setFrom(from); mail.setTo(user.getEmail()); mail.setSubject(subject); mail.setText(body.formatted(otp,otpMinutes));
        try { sendMail(mail); }
        catch (org.springframework.mail.MailException ex) {
            org.slf4j.LoggerFactory.getLogger(AuthFlowService.class).warn("Unable to send authentication email: {}", ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Unable to send email right now. Please try again later.");
        }
    }
    private void sendMail(SimpleMailMessage mail) {
        if(resendApiKey==null || resendApiKey.isBlank()) { mailSender.send(mail); return; }
        try {
            String payload=JSON.writeValueAsString(java.util.Map.of(
                    "from",mail.getFrom(),"to",java.util.List.of(mail.getTo()),
                    "subject",mail.getSubject(),"text",mail.getText()));
            HttpRequest request=HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization","Bearer "+resendApiKey)
                    .header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload,StandardCharsets.UTF_8)).build();
            HttpResponse<Void> response=EMAIL_API_CLIENT.send(request,HttpResponse.BodyHandlers.discarding());
            if(response.statusCode()<200 || response.statusCode()>=300)
                throw new MailSendException("Email API rejected the message (HTTP "+response.statusCode()+").");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MailSendException("Email API request was interrupted.",ex);
        } catch (IOException | JacksonException ex) {
            throw new MailSendException("Email API request failed.",ex);
        }
    }
    private String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }
    private String randomToken(int bytes) { byte[] b=new byte[bytes]; RANDOM.nextBytes(b); return HexFormat.of().formatHex(b); }
    private String sha256(String value) { try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);} }
    private ResponseStatusException invalidOtp(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid verification code.");}
}
