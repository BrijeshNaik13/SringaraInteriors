package com.shringara.interiors.service;

import com.shringara.interiors.dto.EmailRequest;
import com.shringara.interiors.dto.OtpRequest;
import com.shringara.interiors.dto.RegisterRequest;
import com.shringara.interiors.entity.*;
import com.shringara.interiors.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthFlowServiceTest {
    private UserRepository users;
    private AuthChallengeRepository challenges;
    private JwtTokenRepository jwtTokens;
    private BrevoEmailService emailService;
    private BCryptPasswordEncoder encoder;
    private AuthFlowService service;
    @BeforeEach void setup() {
        users=mock(UserRepository.class); challenges=mock(AuthChallengeRepository.class); jwtTokens=mock(JwtTokenRepository.class); emailService=mock(BrevoEmailService.class);
        encoder=new BCryptPasswordEncoder(4); service=new AuthFlowService(users,challenges,jwtTokens,encoder,emailService);
    }
    @Test void registrationCreatesInactiveUserAndEmailsHashedOtp() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false); when(users.existsByUsernameIgnoreCase(any())).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(i->i.getArgument(0));
        var result=service.register(new RegisterRequest("buyer","buyer@example.test","long-enough-password"));
        assertEquals("Verification code sent to your email.",result.message());
        var challenge=org.mockito.ArgumentCaptor.forClass(AuthChallenge.class);
        verify(challenges).save(challenge.capture());
        assertEquals(AuthChallenge.Purpose.EMAIL_VERIFICATION,challenge.getValue().getPurpose());
        assertTrue(encoder.matches(extractCodeFromMail(),challenge.getValue().getTokenHash()));
    }
    @Test void registrationReportsEmailDeliveryFailureWithoutExposingProviderDetails() {
        when(users.existsByEmailIgnoreCase(any())).thenReturn(false); when(users.existsByUsernameIgnoreCase(any())).thenReturn(false);
        when(users.save(any(User.class))).thenAnswer(i->i.getArgument(0));
        doThrow(new EmailDeliveryException("Brevo rejected the email request (HTTP 401)."))
                .when(emailService).sendTextEmail(any(String.class),any(String.class),any(String.class));

        ResponseStatusException error=assertThrows(ResponseStatusException.class,
                ()->service.register(new RegisterRequest("buyer","buyer@example.test","long-enough-password")));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,error.getStatusCode());
        assertEquals("Unable to send email right now. Please try again later.",error.getReason());
    }
    @Test void unknownForgotRequestIsGenericAndSendsNothing() {
        when(users.findByEmailIgnoreCase("missing@example.test")).thenReturn(Optional.empty());
        assertEquals("If an account exists for this email, a verification code has been sent.",service.forgot(new EmailRequest("missing@example.test")));
        verifyNoInteractions(emailService);
    }
    @Test void activeAccountForgotRequestSendsPasswordResetOtp() {
        User user=new User("buyer","buyer@example.test",encoder.encode("long-enough-password"));
        user.setAccountStatus(AccountStatus.ACTIVE);
        when(users.findByEmailIgnoreCase("buyer@example.test")).thenReturn(Optional.of(user));
        assertEquals("If an account exists for this email, a verification code has been sent.",service.forgot(new EmailRequest("buyer@example.test")));
        var challenge=org.mockito.ArgumentCaptor.forClass(AuthChallenge.class);
        verify(challenges).save(challenge.capture());
        assertEquals(AuthChallenge.Purpose.PASSWORD_RESET,challenge.getValue().getPurpose());
        var subject=org.mockito.ArgumentCaptor.forClass(String.class);
        var text=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendTextEmail(org.mockito.ArgumentMatchers.eq("buyer@example.test"),subject.capture(),text.capture());
        assertTrue(subject.getValue().contains("Reset"));
        assertTrue(text.getValue().contains("verification code"));
    }
    @Test void emailVerificationActivatesAccountAndConsumesCode() {
        User user=new User("buyer","buyer@example.test",encoder.encode("long-enough-password"));
        user.setAccountStatus(AccountStatus.INACTIVE);
        AuthChallenge challenge=new AuthChallenge(user,encoder.encode("123456"),AuthChallenge.Purpose.EMAIL_VERIFICATION,java.time.Instant.now().plusSeconds(600));
        when(users.findByEmailIgnoreCase("buyer@example.test")).thenReturn(Optional.of(user));
        when(challenges.findFirstByUser_IdAndPurposeAndUsedAtIsNullOrderByCreatedAtDesc(null,AuthChallenge.Purpose.EMAIL_VERIFICATION)).thenReturn(Optional.of(challenge));
        assertEquals("Email verified successfully. Please log in.",service.verifyEmail(new OtpRequest("buyer@example.test","123456")));
        assertEquals(AccountStatus.ACTIVE,user.getAccountStatus()); assertNotNull(challenge.getUsedAt());
    }
    private String extractCodeFromMail() {
        var captor=org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailService).sendTextEmail(org.mockito.ArgumentMatchers.eq("buyer@example.test"),any(String.class),captor.capture());
        return captor.getValue().split("Your verification code is:\\n")[1].substring(0,6);
    }
}
