package dev.school;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"school.demo=true", "school.demo-password=" + SchoolTest.DEMO})
@AutoConfigureMockMvc
class SchoolTest {
    static final String DEMO = "demo-for-tests";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15");

    static {
        POSTGRES.start();
    }

    @Autowired
    MockMvc web;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    Accounts accounts;
    @Autowired
    People people;
    @Autowired
    Classroom classroom;
    @Autowired
    Money money;
    @Autowired
    Board board;

    private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

    private MockHttpSession signIn(String username, String password) throws Exception {
        var result = web.perform(post("/login").with(csrf()).param("username", username).param("password", password)).andReturn();
        assertThat(result.getResponse().getRedirectedUrl()).as("sign in as " + username).isEqualTo("/");
        return (MockHttpSession) result.getRequest().getSession();
    }

    private MockHttpSession signIn(String username) throws Exception {
        return signIn(username, DEMO);
    }

    private long id(String username) {
        return jdbc.sql("SELECT id FROM users WHERE username = ?").param(username).query(Long.class).single();
    }

    private long classId(String name) {
        return jdbc.sql("SELECT id FROM classes WHERE name = ?").param(name).query(Long.class).single();
    }

    private static MockHttpServletRequestBuilder as(MockHttpSession session, MockHttpServletRequestBuilder request) {
        return request.session(session).with(csrf());
    }

    private Accounts.NewAccount newStudent(String phone) {
        return people.addStudent("Test Child", classId("Class 2"), "Test Parent", phone).getFirst();
    }

    @ParameterizedTest
    @CsvSource({
            "office,/office", "office,/office/students", "office,/office/students?search=a&classId=1", "office,/office/students/new",
            "office,/office/teachers", "office,/office/teachers/new", "office,/notices", "office,/feedback", "office,/password",
            "teacher,/class", "teacher,/class/marks", "teacher,/class/marks?term=2", "teacher,/class/salary", "teacher,/notices",
            "parent,/family", "parent,/notices", "parent,/feedback", "student,/family", "student,/notices"})
    void everyPageOpens(String who, String page) throws Exception {
        web.perform(as(signIn(who), get(page))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Sunrise Public School")))
                .andExpect(content().string(containsString("Sign out")));
    }

    @Test
    void personPagesOpen() throws Exception {
        MockHttpSession office = signIn("office");
        web.perform(as(office, get("/office/students/" + id("student")))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Attendance this year")));
        web.perform(as(office, get("/office/teachers/" + id("teacher")))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Salary payments")));
        web.perform(as(office, get("/office/students/999999"))).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({"teacher,/office", "parent,/office/students", "student,/office", "student,/class", "parent,/class/marks",
            "office,/class", "office,/family", "teacher,/family"})
    void otherRolesAreKeptOut(String who, String page) throws Exception {
        web.perform(as(signIn(who), get(page))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/office", "/class", "/family", "/notices"})
    void nothingOpensWithoutSigningIn(String page) throws Exception {
        web.perform(get(page)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @Test
    void theDeveloperPageOpensForEveryone() throws Exception {
        for (String file : new String[] {"/developer.html", "/developer.css", "/architecture.svg", "/architecture-phone.svg"}) {
            web.perform(get(file)).andExpect(status().isOk());
        }
    }

    @Test
    void changesNeedTheFormToken() throws Exception {
        web.perform(post("/feedback").session(signIn("parent")).param("message", "x")).andExpect(status().isForbidden());
    }

    @Test
    void parentsSeeOnlyTheirOwnChildren() throws Exception {
        MockHttpSession parent = signIn("parent");
        web.perform(as(parent, get("/family?student=" + id("s101")))).andExpect(status().isOk());
        web.perform(as(parent, get("/family?student=" + id("s102")))).andExpect(status().isNotFound());
        web.perform(as(signIn("student"), get("/family?student=" + id("s101")))).andExpect(status().isNotFound());
    }

    @Test
    void signInCannotBeTrickedWithSql() throws Exception {
        for (String attempt : List.of("office' OR '1'='1", "office'--", "' OR 1=1;--")) {
            web.perform(post("/login").with(csrf()).param("username", attempt).param("password", attempt))
                    .andExpect(redirectedUrl("/login?error"));
        }
        assertThat(people.students("%' OR 1=1 --", null)).isEmpty();
        assertThat(people.students("%", null)).isEmpty();
    }

    @Test
    void typedTextIsNeverRunAsHtml() throws Exception {
        MockHttpSession teacher = signIn("teacher");
        web.perform(as(teacher, post("/notices")).param("title", "<script>alert(1)</script>").param("body", "<img src=x>"))
                .andExpect(redirectedUrl("/notices"));
        web.perform(as(teacher, get("/notices"))).andExpect(content().string(not(containsString("<script>alert"))))
                .andExpect(content().string(containsString("&lt;script&gt;alert")));
    }

    @Test
    void newPeopleMustChangeTheirTemporaryPassword() throws Exception {
        Accounts.NewAccount child = newStudent("9811100001");
        MockHttpSession first = signIn(child.username(), child.password());
        web.perform(as(first, get("/family"))).andExpect(redirectedUrl("/password"));
        web.perform(as(first, post("/password")).param("currentPassword", child.password())
                .param("newPassword", "short").param("repeatPassword", "short")).andExpect(flash().attribute("problem", "Use at least 10 characters."));
        web.perform(as(first, post("/password")).param("currentPassword", child.password())
                .param("newPassword", "a longer one").param("repeatPassword", "a longer one")).andExpect(redirectedUrl("/login?changed"));
        web.perform(as(first, get("/family"))).andExpect(redirectedUrl("/login?again"));
        web.perform(as(signIn(child.username(), "a longer one"), get("/family"))).andExpect(status().isOk());
    }

    @Test
    void passwordsAreStoredWithBcryptAndNeverSentBackToTheForm() throws Exception {
        assertThat(jdbc.sql("SELECT password_hash FROM users").query(String.class).list()).allMatch(h -> h.startsWith("{bcrypt}$2"));
        web.perform(as(signIn("parent"), post("/password")).param("currentPassword", "wrong").param("newPassword", "another long one")
                .param("repeatPassword", "another long one")).andExpect(flash().attribute("typed", Map.of()));
    }

    @Test
    void fiveWrongTriesLockTheAccountForAWhile() throws Exception {
        Accounts.NewAccount child = newStudent("9811100002");
        for (int i = 0; i < 5; i++) {
            web.perform(post("/login").with(csrf()).param("username", child.username()).param("password", "wrong"))
                    .andExpect(redirectedUrl("/login?error"));
        }
        web.perform(post("/login").with(csrf()).param("username", child.username()).param("password", child.password()))
                .andExpect(redirectedUrl("/login?error"));
        jdbc.sql("UPDATE users SET locked_until = now() - interval '1 second' WHERE id = ?").param(child.id()).update();
        signIn(child.username(), child.password());
    }

    @Test
    void someoneWhoLeftIsSignedOutAtOnce() throws Exception {
        Accounts.NewAccount child = newStudent("9811100003");
        MockHttpSession session = signIn(child.username(), child.password());
        people.setActive(child.id(), false);
        web.perform(as(session, get("/password"))).andExpect(redirectedUrl("/login?again"));
        web.perform(post("/login").with(csrf()).param("username", child.username()).param("password", child.password()))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void theOfficeCannotLockItselfOut() {
        assertThatThrownBy(() -> people.setActive(id("office"), false)).isInstanceOf(NotFound.class);
        assertThatThrownBy(() -> accounts.resetPassword(id("office"))).isInstanceOf(NotFound.class);
    }

    @Test
    void brothersAndSistersShareOneParentAccount() {
        assertThat(people.addStudent("First Child", classId("Class 1"), "One Parent", "98111 00004")).hasSize(2);
        List<Accounts.NewAccount> second = people.addStudent("Second Child", classId("Class 2"), "One Parent", "+91 9811100004");
        assertThat(second).hasSize(1);
        long parent = people.student(second.getFirst().id()).parentId();
        assertThat(jdbc.sql("SELECT count(*) FROM students WHERE parent_id = ?").param(parent).query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void aRefusedFormSavesNothing() throws Exception {
        long before = jdbc.sql("SELECT count(*) FROM users").query(Long.class).single();
        web.perform(as(signIn("office"), post("/office/students")).header("Referer", "http://localhost/office/students/new")
                        .param("name", "Good Name").param("classId", "" + classId("Class 1")).param("parentName", " ").param("parentPhone", "9811100005"))
                .andExpect(redirectedUrl("/office/students/new")).andExpect(flash().attribute("problem", "Name is missing."));
        assertThat(jdbc.sql("SELECT count(*) FROM users").query(Long.class).single()).isEqualTo(before);
    }

    @Test
    void teachersChangeOnlyTheirOwnClass() throws Exception {
        Me teacher = accounts.loadUserByUsername("teacher");
        long other = id("s101");
        long subject = jdbc.sql("SELECT min(id) FROM subjects").query(Long.class).single();
        assertThatThrownBy(() -> classroom.saveAttendance(teacher, today, Set.of(other))).isInstanceOf(NotFound.class);
        assertThatThrownBy(() -> classroom.saveMarks(teacher, subject, 1, Map.of(other, "99"))).isInstanceOf(NotFound.class);
        assertThat(jdbc.sql("SELECT count(*) FROM attendance WHERE day = ?").param(today).query(Long.class).single()).isZero();
    }

    @Test
    void attendanceIsSavedOncePerDay() {
        Me teacher = accounts.loadUserByUsername("t103");
        Classroom.MyClass group = classroom.classOf(teacher).orElseThrow();
        List<Classroom.Register> all = classroom.register(group, today);
        long child = all.getFirst().id();
        Classroom.Attendance before = classroom.attendance(child);
        LocalDate day = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1);
        boolean newDay = classroom.register(group, day).getFirst().present() == null;
        classroom.saveAttendance(teacher, day, Set.of(child));
        classroom.saveAttendance(teacher, day, Set.of());
        assertThat(classroom.attendance(child).days()).isEqualTo(before.days() + (newDay ? 1 : 0));
        assertThat(classroom.absences(child)).contains(day);
        assertThatThrownBy(() -> classroom.saveAttendance(teacher, today.plusDays(1), Set.of())).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> classroom.saveAttendance(teacher, today.minusDays(15), Set.of())).isInstanceOf(Problem.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"101", "-1", "9.5", "abc"})
    void impossibleMarksAreRefused(String mark) {
        Me teacher = accounts.loadUserByUsername("t104");
        Classroom.MyClass group = classroom.classOf(teacher).orElseThrow();
        long subject = classroom.subjects(group).getFirst().id();
        long child = classroom.marks(group, subject, 3).getFirst().id();
        assertThatThrownBy(() -> classroom.saveMarks(teacher, subject, 3, Map.of(child, mark))).isInstanceOf(Problem.class);
    }

    @Test
    void marksCanBeSavedChangedAndRemoved() {
        Me teacher = accounts.loadUserByUsername("t104");
        Classroom.MyClass group = classroom.classOf(teacher).orElseThrow();
        long subject = classroom.subjects(group).getFirst().id();
        long child = classroom.marks(group, subject, 3).getFirst().id();
        for (String mark : List.of("0", "88", "")) {
            classroom.saveMarks(teacher, subject, 3, Map.of(child, mark));
            Integer saved = classroom.results(child).getFirst().third();
            assertThat(saved == null ? "" : saved.toString()).isEqualTo(mark);
        }
    }

    @Test
    void theSameFeeFormSentTwiceIsRecordedOnce() {
        long child = newStudent("9811100006").id();
        UUID key = UUID.randomUUID();
        money.payFee(child, 5000, key);
        money.payFee(child, 5000, key);
        assertThat(money.fees(child).paid()).isEqualTo(5000);
    }

    @Test
    void paymentsAtTheSameMomentCannotGoOverTheFee() throws Exception {
        long child = newStudent("9811100007").id();
        int fee = money.fees(child).total();
        Callable<Boolean> payAll = () -> {
            try {
                money.payFee(child, fee, UUID.randomUUID());
                return true;
            } catch (Problem tooMuch) {
                return false;
            }
        };
        try (var workers = Executors.newFixedThreadPool(6)) {
            int accepted = 0;
            for (var result : workers.invokeAll(List.of(payAll, payAll, payAll, payAll, payAll, payAll))) {
                if (result.get()) accepted++;
            }
            assertThat(accepted).isEqualTo(1);
        }
        assertThat(money.fees(child).due()).isZero();
    }

    @Test
    void aSalaryIsPaidOnceAMonth() {
        long teacher = people.addTeacher("New Teacher", "9811100008", 30000, null).id();
        assertThat(money.paySalaries(List.of(teacher, teacher))).isEqualTo(1);
        assertThat(money.paySalaries(List.of(teacher))).isZero();
        assertThat(money.salaries(teacher)).hasSize(1);
    }

    @Test
    void aClassHasOneTeacher() {
        assertThatThrownBy(() -> people.addTeacher("Second", "9811100009", 30000, classId("Class 1")))
                .isInstanceOf(Problem.class).hasMessage("That class already has a teacher.");
    }

    @Test
    void classNoticesReachOnlyThatClass() {
        board.post(accounts.loadUserByUsername("teacher"), "For class five", "Hello", classId("Class 1")); // the class in the form is ignored
        assertThat(titles("student")).contains("For class five", "Annual day");
        assertThat(titles("parent")).contains("For class five");
        assertThat(titles("s102")).contains("Annual day").doesNotContain("For class five");
        assertThatThrownBy(() -> board.post(accounts.loadUserByUsername("parent"), "a", "b", null)).isInstanceOf(NotFound.class);
    }

    @Test
    void peopleDeleteOnlyTheirOwnNotices() {
        board.post(accounts.loadUserByUsername("office"), "From the office", "Hello", null);
        long notice = jdbc.sql("SELECT max(id) FROM notices WHERE title = 'From the office'").query(Long.class).single();
        assertThatThrownBy(() -> board.delete(accounts.loadUserByUsername("teacher"), notice)).isInstanceOf(NotFound.class);
        board.delete(accounts.loadUserByUsername("office"), notice);
    }

    private List<String> titles(String username) {
        return board.notices(accounts.loadUserByUsername(username)).stream().map(Board.Notice::title).toList();
    }
}
