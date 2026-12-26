package id.simuji.api;

import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String SESSION_USER = "simuji.user";
    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/register")
    public SessionUser register(@RequestBody AccountRequest request, HttpServletRequest servletRequest) {
        validate(request);
        String username = request.username().trim();
        if (jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, username) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username/NIM sudah digunakan.");
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO users (username, display_name, password_hash, role) VALUES (?, ?, ?, ?)",
                    username, request.displayName().trim(), passwordEncoder.encode(request.password()), request.role());
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username/NIM sudah digunakan.");
        }
        return authenticate(username, request.password(), request.role(), servletRequest);
    }

    @PostMapping("/login")
    public SessionUser login(@RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
        return authenticate(request.username().trim(), request.password(), request.role(), servletRequest);
    }

    @GetMapping("/me")
    public SessionUser me(HttpSession session) {
        Object user = session.getAttribute(SESSION_USER);
        if (user instanceof SessionUser sessionUser) {
            return sessionUser;
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Belum masuk.");
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpSession session) {
        session.invalidate();
        return Map.of("status", "ok");
    }

    private SessionUser authenticate(String username, String password, String role,
            HttpServletRequest servletRequest) {
        HttpSession session = servletRequest.getSession(true);
        return jdbcTemplate.query(
                "SELECT id, username, display_name, password_hash, role FROM users WHERE username = ?",
                (result, rowNumber) -> {
                    if (!passwordEncoder.matches(password, result.getString("password_hash"))
                            || !role.equals(result.getString("role"))) {
                        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Username, password, atau peran tidak sesuai.");
                    }
                    servletRequest.changeSessionId();
                    SessionUser user = new SessionUser(result.getLong("id"), result.getString("username"),
                            result.getString("display_name"), result.getString("role"));
                    session.setAttribute(SESSION_USER, user);
                    return user;
                }, username)
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Username, password, atau peran tidak sesuai."));
    }

    private static void validate(AccountRequest request) {
        try {
            request.validate();
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
        }
    }
}
