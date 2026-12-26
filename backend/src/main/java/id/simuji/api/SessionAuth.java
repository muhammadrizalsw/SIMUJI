package id.simuji.api;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpSession;

@Component
public class SessionAuth {

    public SessionUser requireUser(HttpSession session) {
        Object user = session.getAttribute(AuthController.SESSION_USER);
        if (user instanceof SessionUser sessionUser) {
            return sessionUser;
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Silakan masuk terlebih dahulu.");
    }

    public SessionUser requireRole(HttpSession session, String role) {
        SessionUser user = requireUser(session);
        if (!role.equals(user.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Akun tidak memiliki akses ke fitur ini.");
        }
        return user;
    }
}
