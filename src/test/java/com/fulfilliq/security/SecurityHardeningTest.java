package com.fulfilliq.security;

import com.fulfilliq.config.AdminBootstrapRunner;
import com.fulfilliq.entity.AccountStatus;
import com.fulfilliq.entity.Role;
import com.fulfilliq.entity.User;
import com.fulfilliq.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SecurityHardeningTest {

    @Test
    @DisplayName("Production profile fails startup when JWT_SECRET is missing or too short")
    void prodRejectsMissingOrShortJwtSecret() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("dummy", "1");
        prodEnv.setActiveProfiles("prod");

        assertThrows(IllegalStateException.class, () -> new JwtService("", 60, prodEnv));
        assertThrows(IllegalStateException.class, () -> new JwtService("too-short-secret", 60, prodEnv));
    }

    @Test
    @DisplayName("Production profile accepts JWT_SECRET with 32 or more characters")
    void prodAcceptsStrongJwtSecret() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        String strong = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEF";
        assertDoesNotThrow(() -> new JwtService(strong, 60, prodEnv));
    }

    @Test
    @DisplayName("AdminBootstrapRunner creates hashed SUPER_ADMIN only when none exists")
    void bootstrapsAdminOnlyWhenMissing() {
        UserRepository userRepo = mock(UserRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);

        when(userRepo.findByRoleOrderByFullNameAsc(Role.SUPER_ADMIN)).thenReturn(List.of());
        when(userRepo.existsByEmailIgnoreCase("owner@fulfilliq.test")).thenReturn(false);

        AdminBootstrapRunner runner = new AdminBootstrapRunner(
                userRepo, encoder, "owner@fulfilliq.test", "StrongAdmin!99", "Owner Admin");
        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepo, times(1)).save(captor.capture());
        User saved = captor.getValue();
        assertEquals("owner@fulfilliq.test", saved.getEmail());
        assertEquals(Role.SUPER_ADMIN, saved.getRole());
        assertEquals(AccountStatus.ACTIVE, saved.getStatus());
        assertNotEquals("StrongAdmin!99", saved.getPasswordHash());
        assertTrue(encoder.matches("StrongAdmin!99", saved.getPasswordHash()));

        // Subsequent run sees existing SUPER_ADMIN and skips creation
        when(userRepo.findByRoleOrderByFullNameAsc(Role.SUPER_ADMIN)).thenReturn(List.of(saved));
        runner.run(new DefaultApplicationArguments());
        verify(userRepo, times(1)).save(any());
    }

    @Test
    @DisplayName("AdminBootstrapRunner rejects incomplete or weak bootstrap credentials")
    void rejectsWeakOrPartialBootstrapConfig() {
        UserRepository userRepo = mock(UserRepository.class);
        PasswordEncoder encoder = new BCryptPasswordEncoder(4);
        when(userRepo.findByRoleOrderByFullNameAsc(Role.SUPER_ADMIN)).thenReturn(List.of());

        AdminBootstrapRunner partial = new AdminBootstrapRunner(
                userRepo, encoder, "only-email@test.com", "", "Admin");
        assertThrows(IllegalStateException.class, () -> partial.run(new DefaultApplicationArguments()));

        AdminBootstrapRunner weak = new AdminBootstrapRunner(
                userRepo, encoder, "admin@test.com", "short", "Admin");
        assertThrows(IllegalStateException.class, () -> weak.run(new DefaultApplicationArguments()));
    }
}
