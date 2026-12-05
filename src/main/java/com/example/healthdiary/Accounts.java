package com.example.healthdiary;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class Accounts {
    @Bean
    static SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/register", "/style.css", "/error").permitAll()
                .anyRequest().authenticated())
            .formLogin(login -> login.loginPage("/login").defaultSuccessUrl("/", true))
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
            .build();
    }

    @Bean
    static PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    static UserDetailsService accountDetails(JdbcTemplate db) {
        return login -> db.query("SELECT password_hash FROM diary_account WHERE username = ?",
            (row, index) -> User.withUsername(normalize(login)).password(row.getString(1)).roles("USER").build(),
            normalize(login)).stream().findFirst().orElseThrow(() -> new UsernameNotFoundException("Account unavailable"));
    }

    private final JdbcTemplate db;
    private final PasswordEncoder passwords;

    public Accounts(JdbcTemplate db, PasswordEncoder passwords) {
        this.db = db;
        this.passwords = passwords;
    }

    private static String normalize(String login) {
        return login.strip().toLowerCase(Locale.ROOT);
    }

    @GetMapping("/")
    String diary(Principal user, Model page) {
        page.addAttribute("login", user.getName());
        return "index";
    }

    @GetMapping("/login")
    String login() {
        return "login";
    }

    @GetMapping("/register")
    String register() {
        return "register";
    }

    @PostMapping("/register")
    String register(@RequestParam String username, @RequestParam String password, Model page) {
        String login = normalize(username);
        if (!login.matches("[a-z0-9._-]{3,32}") || password.length() < 12 ||
                password.getBytes(StandardCharsets.UTF_8).length > 72) {
            page.addAttribute("error", "Проверьте логин и пароль. Пароль должен содержать от 12 символов и занимать до 72 байт.");
            return "register";
        }
        int created = db.update("""
            INSERT INTO diary_account (username, password_hash) VALUES (?, ?)
            ON CONFLICT (username) DO NOTHING
            """, login, passwords.encode(password));
        if (created == 0) {
            page.addAttribute("error", "Этот логин уже занят.");
            return "register";
        }
        return "redirect:/login?registered";
    }
}
