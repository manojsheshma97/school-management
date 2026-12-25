package dev.school;

import dev.school.Accounts.NewAccount;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Students, parents, teachers and classes. */
@Service
class People {
    private final JdbcClient jdbc;
    private final Accounts accounts;
    private final Clock clock;

    People(JdbcClient jdbc, Accounts accounts, Clock clock) {
        this.jdbc = jdbc;
        this.accounts = accounts;
        this.clock = clock;
    }

    record SchoolClass(long id, String name, int yearlyFee, String teacher, long students) {
    }

    record Student(long id, String username, String name, boolean active, long classId, String className,
                   long parentId, String parentName, String parentPhone, String parentUsername) {
    }

    record Teacher(long id, String username, String name, String phone, boolean active, int salary, LocalDate joinedOn,
                   String className) {
    }

    private static final String STUDENT = """
            SELECT u.id, u.username, u.name, u.active, c.id AS class_id, c.name AS class_name,
                   p.id AS parent_id, p.name AS parent_name, p.phone AS parent_phone, p.username AS parent_username
            FROM students s JOIN users u ON u.id = s.user_id JOIN classes c ON c.id = s.class_id JOIN users p ON p.id = s.parent_id
            """;
    private static final String TEACHER = """
            SELECT u.id, u.username, u.name, u.phone, u.active, t.salary, t.joined_on, c.name AS class_name
            FROM teachers t JOIN users u ON u.id = t.user_id LEFT JOIN classes c ON c.teacher_id = t.user_id
            """;

    List<SchoolClass> classes() {
        return jdbc.sql("""
                SELECT c.id, c.name, c.yearly_fee, u.name AS teacher,
                       (SELECT count(*) FROM students s JOIN users x ON x.id = s.user_id WHERE s.class_id = c.id AND x.active) AS students
                FROM classes c LEFT JOIN users u ON u.id = c.teacher_id ORDER BY c.id""").query(SchoolClass.class).list();
    }

    List<Student> students(String search, Long classId) {
        String text = search == null ? "" : search.strip();
        return jdbc.sql(STUDENT + """
                WHERE (CAST(:class AS BIGINT) IS NULL OR c.id = :class)
                  AND (strpos(lower(u.name), lower(:text)) > 0 OR strpos(u.username, lower(:text)) > 0)
                ORDER BY u.active DESC, c.id, u.name LIMIT 200""")
                .param("class", classId, java.sql.Types.BIGINT).param("text", text).query(Student.class).list();
    }

    Student student(long id) {
        return jdbc.sql(STUDENT + "WHERE u.id = ?").param(id).query(Student.class).optional().orElseThrow(NotFound::new);
    }

    /** The students this person may see: themselves, or their children. */
    List<Student> family(Me me) {
        return jdbc.sql(STUDENT + "WHERE u.active AND ? IN (s.user_id, s.parent_id) ORDER BY u.name")
                .param(me.id).query(Student.class).list();
    }

    List<Teacher> teachers() {
        return jdbc.sql(TEACHER + "ORDER BY u.active DESC, u.name").query(Teacher.class).list();
    }

    Teacher teacher(long id) {
        return jdbc.sql(TEACHER + "WHERE u.id = ?").param(id).query(Teacher.class).optional().orElseThrow(NotFound::new);
    }

    /** @return the student's account, and the parent's too if this phone number is new */
    @Transactional
    List<NewAccount> addStudent(String name, Long classId, String parentName, String parentPhone) {
        String phone = Text.phone(parentPhone);
        if (classId == null || jdbc.sql("SELECT 1 FROM classes WHERE id = ?").param(classId).query().listOfRows().isEmpty()) {
            throw new Problem("Choose a class.");
        }
        List<NewAccount> made = new ArrayList<>();
        made.add(accounts.create(Role.STUDENT, name, null));
        Long parent = jdbc.sql("SELECT id FROM users WHERE role = 'PARENT' AND phone = ?").param(phone)
                .query(Long.class).optional().orElse(null);
        if (parent == null) {
            NewAccount account = accounts.create(Role.PARENT, parentName, phone);
            made.add(account);
            parent = account.id();
        }
        jdbc.sql("INSERT INTO students (user_id, class_id, parent_id) VALUES (?, ?, ?)")
                .params(made.getFirst().id(), classId, parent).update();
        return made;
    }

    @Transactional
    NewAccount addTeacher(String name, String phone, Integer salary, Long classId) {
        if (salary == null || salary < 1 || salary > 1_000_000) throw new Problem("Enter a monthly salary up to ₹10,00,000.");
        NewAccount account = accounts.create(Role.TEACHER, name, Text.phone(phone));
        jdbc.sql("INSERT INTO teachers (user_id, salary, joined_on) VALUES (?, ?, ?)")
                .params(account.id(), salary, LocalDate.now(clock)).update();
        if (classId != null) {
            int given = jdbc.sql("UPDATE classes SET teacher_id = ? WHERE id = ? AND teacher_id IS NULL")
                    .params(account.id(), classId).update();
            if (given == 0) throw new Problem("That class already has a teacher.");
        }
        return account;
    }

    /** Someone who left cannot sign in. A teacher's class becomes free for another teacher. */
    @Transactional
    void setActive(long id, boolean active) {
        accounts.setActive(id, active);
        if (!active) jdbc.sql("UPDATE classes SET teacher_id = NULL WHERE teacher_id = ?").param(id).update();
    }
}
