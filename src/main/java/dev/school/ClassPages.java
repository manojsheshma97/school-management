package dev.school;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** For teachers only; see Security. The class is always looked up from who is signed in, never taken from the page. */
@Controller
@RequestMapping("/class")
class ClassPages {
    private final Classroom classroom;
    private final Money money;
    private final Clock clock;

    ClassPages(Classroom classroom, Money money, Clock clock) {
        this.classroom = classroom;
        this.money = money;
        this.clock = clock;
    }

    @GetMapping
    String attendance(@AuthenticationPrincipal Me me, Model model,
                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        LocalDate today = LocalDate.now(clock);
        LocalDate shown = day == null || day.isAfter(today) ? today : day;
        classroom.classOf(me).ifPresent(group -> {
            List<Classroom.Register> register = classroom.register(group, shown);
            model.addAttribute("group", group);
            model.addAttribute("register", register);
            model.addAttribute("taken", register.stream().anyMatch(r -> r.present() != null));
        });
        model.addAttribute("day", shown);
        model.addAttribute("today", today);
        return "class/attendance";
    }

    @PostMapping("/attendance")
    String saveAttendance(@AuthenticationPrincipal Me me, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day,
                          @RequestParam(defaultValue = "") Set<Long> present, RedirectAttributes flash) {
        classroom.saveAttendance(me, day, present);
        flash.addFlashAttribute("done", "Attendance saved.");
        return "redirect:/class?day=" + day;
    }

    @GetMapping("/marks")
    String marks(@AuthenticationPrincipal Me me, Model model, @RequestParam(required = false) Long subject,
                 @RequestParam(defaultValue = "1") int term) {
        classroom.classOf(me).ifPresent(group -> {
            List<Classroom.Subject> subjects = classroom.subjects(group);
            long chosen = subject != null ? subject : subjects.getFirst().id();
            model.addAttribute("group", group);
            model.addAttribute("subjects", subjects);
            model.addAttribute("subject", chosen);
            model.addAttribute("rows", classroom.marks(group, chosen, term));
        });
        model.addAttribute("term", term);
        model.addAttribute("terms", Classroom.TERMS);
        return "class/marks";
    }

    @PostMapping("/marks")
    String saveMarks(@AuthenticationPrincipal Me me, @RequestParam long subject, @RequestParam int term,
                     @RequestParam Map<String, String> form, RedirectAttributes flash) {
        Map<Long, String> scores = new HashMap<>();
        form.forEach((name, value) -> {
            if (name.matches("score-[0-9]{1,18}")) scores.put(Long.valueOf(name.substring(6)), value);
        });
        classroom.saveMarks(me, subject, term, scores);
        flash.addFlashAttribute("done", "Marks saved.");
        return "redirect:/class/marks?subject=" + subject + "&term=" + term;
    }

    @GetMapping("/salary")
    String salary(@AuthenticationPrincipal Me me, Model model) {
        model.addAttribute("salaries", money.salaries(me.id));
        return "class/salary";
    }
}
