package dev.school;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
class SharedPages {
    private final Accounts accounts;
    private final Board board;
    private final People people;
    private final Classroom classroom;
    private final SchoolProperties school;

    SharedPages(Accounts accounts, Board board, People people, Classroom classroom, SchoolProperties school) {
        this.accounts = accounts;
        this.board = board;
        this.people = people;
        this.classroom = classroom;
        this.school = school;
    }

    @GetMapping("/")
    String home(@AuthenticationPrincipal Me me) {
        return "redirect:" + switch (Role.valueOf(me.getRole())) {
            case ADMIN -> "/office";
            case TEACHER -> "/class";
            case STUDENT, PARENT -> "/family";
        };
    }

    @GetMapping("/login")
    String login(@AuthenticationPrincipal Me me, Model model) {
        if (me != null) return "redirect:/";
        if (school.demo()) {
            model.addAttribute("demo", DemoData.SIGN_IN);
            model.addAttribute("demoPassword", school.demoPassword());
        }
        return "login";
    }

    @GetMapping("/password")
    String password(@AuthenticationPrincipal Me me, Model model) {
        model.addAttribute("temporary", accounts.state(me.id).orElseThrow(NotFound::new).mustChange());
        return "password";
    }

    /** Changing it ends every session, this one too, so the person signs in again with the new one. */
    @PostMapping("/password")
    String changePassword(@AuthenticationPrincipal Me me, @RequestParam String currentPassword,
                          @RequestParam String newPassword, @RequestParam String repeatPassword) {
        if (!newPassword.equals(repeatPassword)) throw new Problem("The two new passwords are different.");
        accounts.changePassword(me.id, currentPassword, newPassword);
        return "redirect:/login?changed";
    }

    @GetMapping("/notices")
    String notices(@AuthenticationPrincipal Me me, Model model) {
        boolean office = me.getRole().equals("ADMIN");
        model.addAttribute("notices", board.notices(me));
        model.addAttribute("classes", office ? people.classes() : List.of());
        model.addAttribute("group", me.getRole().equals("TEACHER") ? classroom.classOf(me).orElse(null) : null);
        model.addAttribute("canPost", office || model.getAttribute("group") != null);
        return "notices";
    }

    @PostMapping("/notices")
    String post(@AuthenticationPrincipal Me me, @RequestParam String title, @RequestParam String body,
                @RequestParam(required = false) Long classId, RedirectAttributes flash) {
        board.post(me, title, body, classId);
        flash.addFlashAttribute("done", "Notice posted.");
        return "redirect:/notices";
    }

    @PostMapping("/notices/{id}/delete")
    String delete(@AuthenticationPrincipal Me me, @PathVariable long id, RedirectAttributes flash) {
        board.delete(me, id);
        flash.addFlashAttribute("done", "Notice deleted.");
        return "redirect:/notices";
    }

    @GetMapping("/feedback")
    String feedback(@AuthenticationPrincipal Me me, Model model) {
        if (me.getRole().equals("ADMIN")) model.addAttribute("messages", board.feedback());
        return "feedback";
    }

    @PostMapping("/feedback")
    String send(@AuthenticationPrincipal Me me, @RequestParam String message, RedirectAttributes flash) {
        board.send(me, message);
        flash.addFlashAttribute("done", "Thank you. The school office can read your message now.");
        return "redirect:/feedback";
    }
}
