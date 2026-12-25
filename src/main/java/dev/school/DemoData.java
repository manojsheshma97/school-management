package dev.school;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Fills an empty database with a made-up school. Every name and number is invented. */
@Component
@ConditionalOnBooleanProperty("school.demo")
class DemoData implements ApplicationRunner {
    static final Map<String, String> SIGN_IN = new LinkedHashMap<>();

    static {
        SIGN_IN.put("Office", "office");
        SIGN_IN.put("Teacher", "teacher");
        SIGN_IN.put("Parent", "parent");
        SIGN_IN.put("Student", "student");
    }

    private static final String[] FIRST = {"Aarav", "Diya", "Kabir", "Meera", "Rohan", "Anika", "Vivaan", "Isha", "Arjun", "Tara",
            "Dev", "Nisha", "Yash", "Pooja", "Reyansh", "Kavya", "Aditya", "Sara", "Nikhil", "Riya"};
    private static final String[] LAST = {"Rao", "Mehta", "Nair", "Bose", "Joshi", "Kapoor", "Iyer", "Gill"};
    private static final String[] SUBJECTS = {"English", "Hindi", "Mathematics", "Science", "Social studies", "Art"};

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final SchoolProperties school;
    private final Clock clock;
    private final Random random = new Random(7);

    DemoData(JdbcClient jdbc, PasswordEncoder encoder, SchoolProperties school, Clock clock) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.school = school;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (jdbc.sql("SELECT count(*) FROM users").query(Long.class).single() > 0) return;
        String hash = encoder.encode(school.demoPassword());
        LocalDate today = LocalDate.now(clock);
        long office = person("office", hash, "Leela Menon", null, Role.ADMIN);

        List<Long> subjects = new ArrayList<>();
        for (String subject : SUBJECTS) {
            subjects.add(jdbc.sql("INSERT INTO subjects (name) VALUES (?) RETURNING id").param(subject).query(Long.class).single());
        }
        int child = 0;
        for (int grade = 1; grade <= 5; grade++) {
            long teacher = person(grade == 5 ? "teacher" : "t" + (100 + grade), hash,
                    List.of("Farah Khan", "Sunil Das", "Geeta Pillai", "Omar Sheikh", "Asha Verma").get(grade - 1), "90000000" + (10 + grade), Role.TEACHER);
            jdbc.sql("INSERT INTO teachers (user_id, salary, joined_on) VALUES (?, ?, ?)")
                    .params(teacher, 38000 + grade * 2000, today.minusYears(grade).withDayOfMonth(1)).update();
            for (int back = 3; back >= 1; back--) {
                LocalDate month = today.withDayOfMonth(1).minusMonths(back);
                jdbc.sql("INSERT INTO salary_payments (teacher_id, month, amount, paid_on) VALUES (?, ?, ?, ?)")
                        .params(teacher, month, 38000 + grade * 2000, month.plusMonths(1).minusDays(1)).update();
            }
            long group = jdbc.sql("INSERT INTO classes (name, yearly_fee, teacher_id) VALUES (?, ?, ?) RETURNING id")
                    .params("Class " + grade, 20000 + grade * 4000, teacher).query(Long.class).single();
            for (long subject : subjects) {
                jdbc.sql("INSERT INTO class_subjects (class_id, subject_id) VALUES (?, ?)").params(group, subject).update();
            }
            for (int seat = 0; seat < 8; seat++, child++) {
                student(child, grade, group, hash, subjects, today);
            }
        }
        // The demo parent also has a child in Class 1, to show a family with two children.
        jdbc.sql("""
                UPDATE students SET parent_id = (SELECT id FROM users WHERE username = 'parent')
                WHERE user_id = (SELECT id FROM users WHERE username = 's101')""").update();
        jdbc.sql("""
                INSERT INTO notices (title, body, class_id, author_id) VALUES
                ('Annual day', 'Annual day is on the last Friday of next month. Rehearsals start on Monday after school.', NULL, :office),
                ('Science project', 'Please bring your model of the water cycle on Thursday.',
                 (SELECT id FROM classes WHERE name = 'Class 5'), (SELECT id FROM users WHERE username = 'teacher'))""")
                .param("office", office).update();
        jdbc.sql("INSERT INTO feedback (user_id, message) SELECT id, 'Could the school bus stop nearer to the park gate?' FROM users WHERE username = 'parent'")
                .update();
    }

    private void student(int child, int grade, long group, String hash, List<Long> subjects, LocalDate today) {
        boolean star = child == 32; // the first student of Class 5
        String last = LAST[(child * 3 + grade) % LAST.length];
        long parent = person(star ? "parent" : "p" + (101 + child), hash, FIRST[(child * 7 + 3) % FIRST.length] + " " + last,
                "80000" + (10000 + child), Role.PARENT);
        long student = person(star ? "student" : "s" + (101 + child), hash, FIRST[child % FIRST.length] + " " + last, null, Role.STUDENT);
        jdbc.sql("INSERT INTO students (user_id, class_id, parent_id) VALUES (?, ?, ?)").params(student, group, parent).update();
        for (LocalDate day = today.minusDays(60); day.isBefore(today); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            jdbc.sql("INSERT INTO attendance (student_id, day, present) VALUES (?, ?, ?)")
                    .params(student, day, random.nextInt(100) < 93).update();
        }
        int level = 55 + random.nextInt(30);
        for (long subject : subjects) {
            for (int term = 1; term <= 2; term++) {
                jdbc.sql("INSERT INTO marks (student_id, subject_id, term, score) VALUES (?, ?, ?, ?)")
                        .params(student, subject, term, Math.min(100, level + random.nextInt(20) - 5)).update();
            }
        }
        int fee = 20000 + grade * 4000;
        if (child % 4 != 3) {
            jdbc.sql("INSERT INTO fee_payments (student_id, amount, paid_on, request_key) VALUES (?, ?, ?, gen_random_uuid())")
                    .params(student, child % 4 == 0 ? fee / 2 : fee, Money.yearStart(clock)).update();
        }
    }

    private long person(String username, String hash, String name, String phone, Role role) {
        return jdbc.sql("INSERT INTO users (username, password_hash, name, phone, role, must_change) VALUES (?, ?, ?, ?, ?, FALSE) RETURNING id")
                .params(username, hash, name, phone, role.name()).query(Long.class).single();
    }
}
