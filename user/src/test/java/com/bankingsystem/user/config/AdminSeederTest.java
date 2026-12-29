package com.bankingsystem.user.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.bankingsystem.user.entity.Role;
import com.bankingsystem.user.entity.User;
import com.bankingsystem.user.repository.UserRepository;

class AdminSeederTest {

    @Mock
    private UserRepository userRepository;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private AdminSeeder seeder;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        seeder = new AdminSeeder(userRepository, encoder);
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of());
        when(userRepository.findByUsername(any())).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void aStartWithNoPasswordConfiguredRefusesToInventOne() {
        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("No operator password is configured");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void thePasswordThisRepositoryPublishesIsRefused() {
        configure("12345678", null, false);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("publishes");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void aPasswordTooShortForAnOperatorIsRefused() {
        configure("short", null, false);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("shorter than 12");
    }

    @Test
    void theOperatorIsCreatedWithThePasswordTheStackGenerated(@TempDir Path directory) throws Exception {
        Path passwordFile = directory.resolve("admin_password");
        Files.writeString(passwordFile, "generated-by-the-stack-9F3k2");
        configure("", passwordFile.toString(), false);

        seeder.run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@admin.com");
        assertThat(encoder.matches("generated-by-the-stack-9F3k2", saved.getValue().getPassword())).isTrue();
    }

    @Test
    void anOperatorThatAlreadyExistsKeepsThePasswordItHas() {
        User operator = User.builder()
                .id(4L)
                .fullName("System Administrator")
                .username("admin@admin.com")
                .email("admin@admin.com")
                .password(encoder.encode("the-password-they-chose"))
                .role(Role.ADMIN)
                .active(true)
                .totpEnabled(false)
                .build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(operator));
        configure("another-operator-password", null, false);

        seeder.run(null);

        verify(userRepository, never()).save(any(User.class));
        assertThat(encoder.matches("the-password-they-chose", operator.getPassword())).isTrue();
    }

    @Test
    void theResetFlagSetsItOnceForADatabaseWhosePasswordIsUnknown() {
        User operator = User.builder()
                .id(4L)
                .fullName("System Administrator")
                .username("admin@admin.com")
                .email("admin@admin.com")
                .password(encoder.encode("nobody-knows-this-one"))
                .role(Role.ADMIN)
                .active(true)
                .totpEnabled(false)
                .build();
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(operator));
        configure("a-fresh-operator-password", null, true);

        seeder.run(null);

        assertThat(encoder.matches("a-fresh-operator-password", operator.getPassword())).isTrue();
    }

    private void configure(String password, String passwordFile, boolean reset) {
        ReflectionTestUtils.setField(seeder, "adminUsername", "admin@admin.com");
        ReflectionTestUtils.setField(seeder, "adminEmail", "admin@admin.com");
        ReflectionTestUtils.setField(seeder, "adminPassword", password);
        ReflectionTestUtils.setField(seeder, "adminPasswordFile", passwordFile);
        ReflectionTestUtils.setField(seeder, "resetPassword", reset);
    }
}
