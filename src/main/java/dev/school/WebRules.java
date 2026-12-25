package dev.school;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Ends sessions that are out of date, and holds people with a temporary password on the password page. */
@Configuration
class WebRules implements WebMvcConfigurer, HandlerInterceptor {
    private final Accounts accounts;

    WebRules(Accounts accounts) {
        this.accounts = accounts;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).excludePathPatterns("/login", "/error", "/app.css", "/app.js", "/icon.svg");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Authentication who = SecurityContextHolder.getContext().getAuthentication();
        if (who == null || !(who.getPrincipal() instanceof Me me)) return true;
        Accounts.State now = accounts.state(me.id).orElse(null);
        if (now == null || !now.active() || now.version() != me.version) {
            SecurityContextHolder.clearContext();
            if (request.getSession(false) != null) request.getSession(false).invalidate();
            response.sendRedirect("/login?again");
            return false;
        }
        if (now.mustChange() && !request.getRequestURI().equals("/password")) {
            response.sendRedirect("/password");
            return false;
        }
        return true;
    }
}
