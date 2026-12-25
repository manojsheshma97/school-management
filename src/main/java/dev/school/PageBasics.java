package dev.school;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

/** What every page needs, and how a problem is shown. */
@ControllerAdvice
class PageBasics {
    private final SchoolProperties school;

    PageBasics(SchoolProperties school) {
        this.school = school;
    }

    @ModelAttribute("me")
    Me me(@AuthenticationPrincipal Me me) {
        return me;
    }

    @ModelAttribute("school")
    String school() {
        return school.name();
    }

    @ModelAttribute("path")
    String path(HttpServletRequest request) {
        return request.getRequestURI();
    }

    /** Goes back to the form, with the message and what was typed. Passwords are not kept. */
    @ExceptionHandler(Problem.class)
    RedirectView problem(Problem problem, HttpServletRequest request, RedirectAttributes flash) {
        Map<String, String> typed = new HashMap<>();
        request.getParameterMap().forEach((name, values) -> {
            if (!name.toLowerCase().contains("password") && !name.equals("_csrf")) typed.put(name, values[0]);
        });
        flash.addFlashAttribute("problem", problem.getMessage());
        flash.addFlashAttribute("typed", typed);
        RedirectView back = new RedirectView(previousPage(request.getHeader("Referer")));
        back.setExpandUriTemplateVariables(false);
        return back;
    }

    /** Only the path is used, so this can never lead to another website. */
    static String previousPage(String referer) {
        try {
            URI from = URI.create(referer);
            String path = from.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//") || path.contains("\\")) return "/";
            return from.getRawQuery() == null ? path : path + "?" + from.getRawQuery();
        } catch (IllegalArgumentException | NullPointerException e) {
            return "/";
        }
    }
}
