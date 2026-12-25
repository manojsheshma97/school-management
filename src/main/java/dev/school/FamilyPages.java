package dev.school;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/** For students and parents. */
@Controller
class FamilyPages {
    private final People people;
    private final Classroom classroom;
    private final Money money;

    FamilyPages(People people, Classroom classroom, Money money) {
        this.people = people;
        this.classroom = classroom;
        this.money = money;
    }

    @GetMapping("/family")
    String home(@AuthenticationPrincipal Me me, @RequestParam(required = false) Long student, Model model) {
        List<People.Student> family = people.family(me);
        model.addAttribute("family", family);
        if (family.isEmpty()) return "family/home";
        // Only someone in this person's own family can be opened, whatever number is in the address.
        People.Student shown = student == null ? family.getFirst()
                : family.stream().filter(s -> s.id() == student).findFirst().orElseThrow(NotFound::new);
        model.addAttribute("student", shown);
        model.addAttribute("attendance", classroom.attendance(shown.id()));
        model.addAttribute("absences", classroom.absences(shown.id()));
        model.addAttribute("results", classroom.results(shown.id()));
        model.addAttribute("fees", money.fees(shown.id()));
        model.addAttribute("payments", money.payments(shown.id()));
        return "family/home";
    }
}
