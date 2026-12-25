package dev.school;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Attendance and marks. A teacher can only change their own class. */
@Service
class Classroom {
    static final Map<Integer, String> TERMS = new java.util.TreeMap<>(Map.of(1, "First term", 2, "Mid-year", 3, "Final"));
    private static final int DAYS_BACK = 14;

    private final JdbcClient jdbc;
    private final Clock clock;

    Classroom(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    record MyClass(long id, String name) {
    }

    record Subject(long id, String name) {
    }

    /** @param present empty if attendance was not taken that day */
    record Register(long id, String name, String username, Boolean present) {
    }

    record MarkRow(long id, String name, String username, Integer score) {
    }

    record Attendance(long days, long present) {
        public Long percent() {
            return days == 0 ? null : Math.round(100.0 * present / days);
        }
    }

    record Result(String subject, Integer first, Integer second, Integer third) {
    }

    Optional<MyClass> classOf(Me teacher) {
        return jdbc.sql("SELECT id, name FROM classes WHERE teacher_id = ?").param(teacher.id).query(MyClass.class).optional();
    }

    private MyClass required(Me teacher) {
        return classOf(teacher).orElseThrow(NotFound::new);
    }

    List<Register> register(MyClass group, LocalDate day) {
        return jdbc.sql("""
                SELECT u.id, u.name, u.username, a.present FROM students s JOIN users u ON u.id = s.user_id
                LEFT JOIN attendance a ON a.student_id = u.id AND a.day = ? WHERE s.class_id = ? AND u.active ORDER BY u.name""")
                .params(day, group.id).query(Register.class).list();
    }

    @Transactional
    void saveAttendance(Me teacher, LocalDate day, Set<Long> present) {
        MyClass group = required(teacher);
        LocalDate today = LocalDate.now(clock);
        if (day.isAfter(today)) throw new Problem("That day has not come yet.");
        if (day.isBefore(today.minusDays(DAYS_BACK))) throw new Problem("Attendance can be changed for " + DAYS_BACK + " days only.");
        Set<Long> unknown = new HashSet<>(present);
        for (Register student : register(group, day)) {
            unknown.remove(student.id);
            jdbc.sql("""
                    INSERT INTO attendance (student_id, day, present) VALUES (?, ?, ?)
                    ON CONFLICT (student_id, day) DO UPDATE SET present = excluded.present""")
                    .params(student.id, day, present.contains(student.id)).update();
        }
        if (!unknown.isEmpty()) throw new NotFound();
    }

    List<Subject> subjects(MyClass group) {
        return jdbc.sql("SELECT s.id, s.name FROM subjects s JOIN class_subjects c ON c.subject_id = s.id WHERE c.class_id = ? ORDER BY s.id")
                .param(group.id).query(Subject.class).list();
    }

    List<MarkRow> marks(MyClass group, long subject, int term) {
        return jdbc.sql("""
                SELECT u.id, u.name, u.username, m.score FROM students s JOIN users u ON u.id = s.user_id
                LEFT JOIN marks m ON m.student_id = u.id AND m.subject_id = ? AND m.term = ?
                WHERE s.class_id = ? AND u.active ORDER BY u.name""")
                .params(subject, term, group.id).query(MarkRow.class).list();
    }

    /** @param scores by student id; an empty value removes the mark */
    @Transactional
    void saveMarks(Me teacher, long subject, int term, Map<Long, String> scores) {
        MyClass group = required(teacher);
        if (!TERMS.containsKey(term) || subjects(group).stream().noneMatch(s -> s.id == subject)) throw new NotFound();
        Set<Long> unknown = new HashSet<>(scores.keySet());
        for (MarkRow student : marks(group, subject, term)) {
            if (!unknown.remove(student.id)) continue;
            String typed = scores.get(student.id).strip();
            if (typed.isEmpty()) {
                jdbc.sql("DELETE FROM marks WHERE student_id = ? AND subject_id = ? AND term = ?")
                        .params(student.id, subject, term).update();
                continue;
            }
            if (!typed.matches("[0-9]{1,3}") || Integer.parseInt(typed) > 100) {
                throw new Problem("The mark for " + student.name + " must be a whole number from 0 to 100.");
            }
            jdbc.sql("""
                    INSERT INTO marks (student_id, subject_id, term, score) VALUES (?, ?, ?, ?)
                    ON CONFLICT (student_id, subject_id, term) DO UPDATE SET score = excluded.score""")
                    .params(student.id, subject, term, Integer.parseInt(typed)).update();
        }
        if (!unknown.isEmpty()) throw new NotFound();
    }

    Attendance attendance(long student) {
        return jdbc.sql("SELECT count(*) AS days, count(*) FILTER (WHERE present) AS present FROM attendance WHERE student_id = ? AND day >= ?")
                .params(student, Money.yearStart(clock)).query(Attendance.class).single();
    }

    List<LocalDate> absences(long student) {
        return jdbc.sql("SELECT day FROM attendance WHERE student_id = ? AND NOT present AND day >= ? ORDER BY day DESC LIMIT 10")
                .params(student, Money.yearStart(clock)).query(LocalDate.class).list();
    }

    List<Result> results(long student) {
        return jdbc.sql("""
                SELECT s.name AS subject, max(m.score) FILTER (WHERE m.term = 1) AS first,
                       max(m.score) FILTER (WHERE m.term = 2) AS second, max(m.score) FILTER (WHERE m.term = 3) AS third
                FROM students t JOIN class_subjects c ON c.class_id = t.class_id JOIN subjects s ON s.id = c.subject_id
                LEFT JOIN marks m ON m.subject_id = s.id AND m.student_id = t.user_id
                WHERE t.user_id = ? GROUP BY s.id ORDER BY s.id""").param(student).query(Result.class).list();
    }
}
