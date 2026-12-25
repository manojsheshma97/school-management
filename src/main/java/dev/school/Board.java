package dev.school;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Notices to the school or a class, and feedback to the office. */
@Service
class Board {
    private final JdbcClient jdbc;

    Board(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Notice(long id, String title, String body, String className, String author, LocalDateTime at, boolean mine) {
    }

    record Feedback(String name, String role, String message, LocalDateTime at) {
    }

    /** The office sees every notice. Others see those for the whole school and for their own or their children's class. */
    List<Notice> notices(Me me) {
        return jdbc.sql("""
                SELECT n.id, n.title, n.body, c.name AS class_name, u.name AS author,
                       n.created_at AT TIME ZONE 'Asia/Kolkata' AS at, (n.author_id = :me OR :office) AS mine
                FROM notices n JOIN users u ON u.id = n.author_id LEFT JOIN classes c ON c.id = n.class_id
                WHERE :office OR n.class_id IS NULL OR n.author_id = :me OR c.teacher_id = :me
                   OR EXISTS (SELECT 1 FROM students s WHERE s.class_id = n.class_id AND :me IN (s.user_id, s.parent_id))
                ORDER BY n.id DESC LIMIT 50""")
                .param("me", me.id).param("office", me.getRole().equals("ADMIN")).query(Notice.class).list();
    }

    /** @param classId empty means the whole school, which only the office may choose */
    @Transactional
    void post(Me me, String title, String body, Long classId) {
        Long target = classId;
        if (me.getRole().equals("TEACHER")) {
            target = jdbc.sql("SELECT id FROM classes WHERE teacher_id = ?").param(me.id).query(Long.class)
                    .optional().orElseThrow(NotFound::new);
        } else if (!me.getRole().equals("ADMIN")) {
            throw new NotFound();
        }
        if (target != null && jdbc.sql("SELECT 1 FROM classes WHERE id = ?").param(target).query().listOfRows().isEmpty()) {
            throw new Problem("Choose a class.");
        }
        jdbc.sql("INSERT INTO notices (title, body, class_id, author_id) VALUES (?, ?, ?, ?)")
                .params(Text.required(title, "Title", 120), Text.required(body, "Message", 2000), target, me.id).update();
    }

    @Transactional
    void delete(Me me, long id) {
        int gone = jdbc.sql("DELETE FROM notices WHERE id = ? AND (author_id = ? OR ?)")
                .params(id, me.id, me.getRole().equals("ADMIN")).update();
        if (gone == 0) throw new NotFound();
    }

    @Transactional
    void send(Me me, String message) {
        jdbc.sql("INSERT INTO feedback (user_id, message) VALUES (?, ?)")
                .params(me.id, Text.required(message, "Message", 1000)).update();
    }

    List<Feedback> feedback() {
        return jdbc.sql("""
                SELECT u.name, u.role, f.message, f.created_at AT TIME ZONE 'Asia/Kolkata' AS at
                FROM feedback f JOIN users u ON u.id = f.user_id ORDER BY f.id DESC LIMIT 100""").query(Feedback.class).list();
    }
}
