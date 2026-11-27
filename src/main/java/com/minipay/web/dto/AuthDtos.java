package com.minipay.web.dto;

import com.minipay.domain.Account;
import com.minipay.domain.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/** Request and response shapes for sign-up, login and "who am I". */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record SignupRequest(
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 25) String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 4, max = 4) String pin,
            @Size(min = 3, max = 3) String currency) {

        /** Never print the password or PIN, even in logs or debugger output. */
        @Override
        public String toString() {
            return "SignupRequest[email=" + email + "]";
        }
    }

    public record LoginRequest(@NotBlank String identifier, @NotBlank String password) {
        @Override
        public String toString() {
            return "LoginRequest[identifier=" + identifier + "]";
        }
    }

    public record VerifyRequest(@NotBlank @Size(max = 254) String identifier, @NotBlank @Size(max = 10) String code) {
        @Override
        public String toString() {
            return "VerifyRequest[identifier=" + identifier + "]";
        }
    }

    public record ResendRequest(@NotBlank @Size(max = 254) String identifier) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(max = 254) String identifier,
                                       @NotBlank @Size(max = 10) String code,
                                       @NotBlank @Size(min = 8, max = 72) String newPassword) {
        @Override
        public String toString() {
            return "ResetPasswordRequest[identifier=" + identifier + "]";
        }
    }

    public record ResetPinRequest(@NotBlank @Size(max = 10) String code, @NotBlank @Size(min = 4, max = 4) String newPin) {
        @Override
        public String toString() {
            return "ResetPinRequest[***]";
        }
    }

    public record CodeSent(String maskedEmail) {
    }

    /** Sign-up result: the next step is entering the emailed code. */
    public record SignupResponse(String status, String maskedEmail) {
    }

    public record WalletView(UUID id, String currency, BigDecimal balance) {
        public static WalletView from(Account a) {
            return new WalletView(a.getId(), a.getCurrency(), a.getBalance());
        }
    }

    public record MeResponse(UUID id, String fullName, String email, String phone, String role, boolean frozen,
                             WalletView wallet) {
        public static MeResponse from(User u, Account wallet) {
            return new MeResponse(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole().name(),
                    u.isFrozen(), WalletView.from(wallet));
        }
    }
}
