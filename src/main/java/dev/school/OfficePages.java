package dev.school;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** For the school office only; see Security. */
@Controller
@RequestMapping("/office")
class OfficePages {
    private final People people;
    private final Accounts accounts;
    private final Classroom classroom;
    private final Money money;

    OfficePages(People people, Accounts accounts, Classroom classroom, Money money) {
        this.people = people;
        this.accounts = accounts;
        this.classroom = classroom;
        this.money = money;
    }

    @GetMapping
    String home(Model model) {
        List<People.SchoolClass> classes = people.classes();
        model.addAttribute("classes", classes);
        model.addAttribute("studentCount", classes.stream().mapToLong(People.SchoolClass::students).sum());
        model.addAttribute("teacherCount", people.teachers().stream().filter(People.Teacher::active).count());
        model.addAttribute("totals", money.totals());
        return "office/home";
    }

    @GetMapping("/students")
    String students(@RequestParam(defaultValue = "") String search, @RequestParam(required = false) Long classId, Model model) {
        model.addAttribute("students", people.students(search, classId));
        model.addAttribute("classes", people.classes());
        model.addAttribute("search", search);
        model.addAttribute("classId", classId);
        return "office/students";
    }

    @GetMapping("/students/new")
    String newStudent(Model model) {
        model.addAttribute("classes", people.classes());
        return "office/student-new";
    }

    @PostMapping("/students")
    String addStudent(@RequestParam String name, @RequestParam(required = false) Long classId,
                      @RequestParam String parentName, @RequestParam String parentPhone, RedirectAttributes flash) {
        List<Accounts.NewAccount> made = people.addStudent(name, classId, parentName, parentPhone);
        flash.addFlashAttribute("accounts", made);
        if (made.size() == 1) flash.addFlashAttribute("done", "The parent already has an account, so the student was added to it.");
        return "redirect:/office/students/" + made.getFirst().id();
    }

    @GetMapping("/students/{id}")
    String student(@PathVariable long id, Model model) {
        model.addAttribute("student", people.student(id));
        model.addAttribute("fees", money.fees(id));
        model.addAttribute("payments", money.payments(id));
        model.addAttribute("attendance", classroom.attendance(id));
        model.addAttribute("absences", classroom.absences(id));
        model.addAttribute("results", classroom.results(id));
        model.addAttribute("requestKey", UUID.randomUUID());
        return "office/student";
    }

    @PostMapping("/students/{id}/fees")
    String payFee(@PathVariable long id, @RequestParam(required = false) Integer amount, @RequestParam UUID requestKey,
                  RedirectAttributes flash) {
        money.payFee(id, amount, requestKey);
        flash.addFlashAttribute("done", "Payment recorded.");
        return "redirect:/office/students/" + id;
    }

    @GetMapping("/teachers")
    String teachers(Model model) {
        model.addAttribute("teachers", people.teachers());
        model.addAttribute("unpaid", money.unpaidThisMonth());
        model.addAttribute("month", money.thisMonth());
        return "office/teachers";
    }

    @GetMapping("/teachers/new")
    String newTeacher(Model model) {
        model.addAttribute("classes", people.classes().stream().filter(c -> c.teacher() == null).toList());
        return "office/teacher-new";
    }

    @PostMapping("/teachers")
    String addTeacher(@RequestParam String name, @RequestParam String phone, @RequestParam(required = false) Integer salary,
                      @RequestParam(required = false) Long classId, RedirectAttributes flash) {
        Accounts.NewAccount made = people.addTeacher(name, phone, salary, classId);
        flash.addFlashAttribute("accounts", List.of(made));
        return "redirect:/office/teachers/" + made.id();
    }

    @GetMapping("/teachers/{id}")
    String teacher(@PathVariable long id, Model model) {
        model.addAttribute("teacher", people.teacher(id));
        model.addAttribute("salaries", money.salaries(id));
        return "office/teacher";
    }

    @PostMapping("/salaries")
    String paySalaries(@RequestParam(defaultValue = "") List<Long> teacher, RedirectAttributes flash) {
        if (teacher.isEmpty()) throw new Problem("Choose at least one teacher.");
        int paid = money.paySalaries(teacher);
        flash.addFlashAttribute("done", paid == 1 ? "1 salary recorded." : paid + " salaries recorded.");
        return "redirect:/office/teachers";
    }

    @PostMapping("/accounts/{id}/password")
    String resetPassword(@PathVariable long id, @RequestParam long page, RedirectAttributes flash) {
        flash.addFlashAttribute("accounts", List.of(accounts.resetPassword(id)));
        return "redirect:" + pageOf(page);
    }

    @PostMapping("/accounts/{id}/active")
    String setActive(@PathVariable long id, @RequestParam boolean active, RedirectAttributes flash) {
        people.setActive(id, active);
        flash.addFlashAttribute("done", active ? "This person can sign in again." : "This person can no longer sign in.");
        return "redirect:" + pageOf(id);
    }

    private String pageOf(long id) {
        boolean teacher = people.teachers().stream().anyMatch(t -> t.id() == id);
        return (teacher ? "/office/teachers/" : "/office/students/") + id;
    }
}
