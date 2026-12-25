package dev.school;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Fees and salaries. This records money that was already paid; it does not move any. */
@Service
class Money {
    private final JdbcClient jdbc;
    private final Clock clock;

    Money(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    record Fees(int total, long paid) {
        public long due() {
            return Math.max(total - paid, 0);
        }

        public long percent() {
            return total == 0 ? 100 : Math.min(100 * paid / total, 100);
        }
    }

    record Payment(long id, int amount, LocalDate paidOn) {
    }

    record Salary(LocalDate month, int amount, LocalDate paidOn) {
    }

    record Unpaid(long id, String name, String username, int salary) {
    }

    record Totals(long feesPaid, long feesDue) {
    }

    /** The school year starts on 1 April. */
    static LocalDate yearStart(Clock clock) {
        LocalDate today = LocalDate.now(clock);
        LocalDate april = today.withMonth(4).withDayOfMonth(1);
        return today.isBefore(april) ? april.minusYears(1) : april;
    }

    Fees fees(long student) {
        return jdbc.sql("""
                SELECT c.yearly_fee AS total,
                       (SELECT coalesce(sum(amount), 0) FROM fee_payments WHERE student_id = s.user_id AND paid_on >= ?) AS paid
                FROM students s JOIN classes c ON c.id = s.class_id WHERE s.user_id = ?""")
                .params(yearStart(clock), student).query(Fees.class).optional().orElseThrow(NotFound::new);
    }

    List<Payment> payments(long student) {
        return jdbc.sql("SELECT id, amount, paid_on FROM fee_payments WHERE student_id = ? AND paid_on >= ? ORDER BY id DESC")
                .params(student, yearStart(clock)).query(Payment.class).list();
    }

    @Transactional
    void payFee(long student, Integer amount, UUID requestKey) {
        // Locking the student makes two payments at the same moment wait for each other, so together they cannot go over.
        jdbc.sql("SELECT user_id FROM students WHERE user_id = ? FOR UPDATE").param(student).query(Long.class)
                .optional().orElseThrow(NotFound::new);
        if (!jdbc.sql("SELECT 1 FROM fee_payments WHERE request_key = ?").param(requestKey).query().listOfRows().isEmpty()) return;
        long due = fees(student).due();
        if (amount == null || amount < 1) throw new Problem("Enter an amount in whole rupees.");
        if (amount > due) throw new Problem("That is more than the " + new Rupees().of(due) + " still due.");
        jdbc.sql("INSERT INTO fee_payments (student_id, amount, paid_on, request_key) VALUES (?, ?, ?, ?)")
                .params(student, amount, LocalDate.now(clock), requestKey).update();
    }

    Totals totals() {
        return jdbc.sql("""
                SELECT coalesce(sum(p.paid), 0) AS fees_paid, coalesce(sum(greatest(c.yearly_fee - p.paid, 0)), 0) AS fees_due
                FROM students s JOIN users u ON u.id = s.user_id AND u.active JOIN classes c ON c.id = s.class_id
                CROSS JOIN LATERAL (SELECT coalesce(sum(amount), 0) AS paid FROM fee_payments
                                    WHERE student_id = s.user_id AND paid_on >= ?) p""")
                .param(yearStart(clock)).query(Totals.class).single();
    }

    LocalDate thisMonth() {
        return LocalDate.now(clock).withDayOfMonth(1);
    }

    List<Unpaid> unpaidThisMonth() {
        return jdbc.sql("""
                SELECT u.id, u.name, u.username, t.salary FROM teachers t JOIN users u ON u.id = t.user_id
                WHERE u.active AND NOT EXISTS (SELECT 1 FROM salary_payments p WHERE p.teacher_id = u.id AND p.month = ?)
                ORDER BY u.name""").param(thisMonth()).query(Unpaid.class).list();
    }

    /** @return how many were recorded; anyone already paid for this month is left out */
    @Transactional
    int paySalaries(List<Long> teachers) {
        int paid = 0;
        for (long teacher : teachers) {
            paid += jdbc.sql("""
                    INSERT INTO salary_payments (teacher_id, month, amount, paid_on)
                    SELECT t.user_id, ?, t.salary, ? FROM teachers t JOIN users u ON u.id = t.user_id AND u.active WHERE t.user_id = ?
                    ON CONFLICT DO NOTHING""").params(thisMonth(), LocalDate.now(clock), teacher).update();
        }
        return paid;
    }

    List<Salary> salaries(long teacher) {
        return jdbc.sql("SELECT month, amount, paid_on FROM salary_payments WHERE teacher_id = ? ORDER BY month DESC LIMIT 24")
                .param(teacher).query(Salary.class).list();
    }
}
