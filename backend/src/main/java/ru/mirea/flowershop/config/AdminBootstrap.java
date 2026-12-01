package ru.mirea.flowershop.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.domain.UserAccount;
import ru.mirea.flowershop.repository.RoleRepository;
import ru.mirea.flowershop.repository.UserAccountRepository;
import ru.mirea.flowershop.security.PasswordPolicy;

import java.util.Locale;
import java.util.regex.Pattern;

@Component
@ConditionalOnProperty(name = "app.bootstrap-admin.enabled", havingValue = "true")
public class AdminBootstrap implements ApplicationRunner {
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private final UserAccountRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwords;
    private final Environment environment;

    public AdminBootstrap(UserAccountRepository users, RoleRepository roles, PasswordEncoder passwords,
                          Environment environment) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.environment = environment;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = environment.getProperty("app.bootstrap-admin.email", "").strip().toLowerCase(Locale.ROOT);
        if (email.length() > 150 || !EMAIL.matcher(email).matches()) {
            throw new IllegalStateException("Set a valid BOOTSTRAP_ADMIN_EMAIL");
        }
        var admin = roles.lockByName(RoleName.ADMIN).orElseThrow(
                () -> new IllegalStateException("ADMIN role is missing from the database"));
        if (users.findByEmailIgnoreCase(email).isPresent()) {
            return;
        }
        String password = environment.getProperty("app.bootstrap-admin.password", "");
        String name = environment.getProperty("app.bootstrap-admin.name", "Administrator").strip();
        if (!PasswordPolicy.accepts(password) || name.isEmpty() || name.length() > 150) {
            throw new IllegalStateException("Invalid bootstrap administrator name or temporary password");
        }

        var user = new UserAccount();
        user.setEmail(email);
        user.setFullName(name);
        user.setPasswordHash(passwords.encode(password));
        user.setActive(true);
        user.setMustChangePassword(true);
        user.getRoles().add(admin);
        users.save(user);
    }
}
