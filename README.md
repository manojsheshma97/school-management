# School management

One place for a school's attendance, marks, fees, salaries and notices, with a separate view for the office, teachers, students and parents.

Built with Spring Boot and PostgreSQL. Everyone in the demo is made up.

## Start
Needs Java 27, Maven and Docker.
```bash
./start.sh
```
Open http://localhost:8096 and choose Office, Teacher, Parent or Student under "Try the demo".

To stop the app and its database, run `./stop.sh`. The demo data is kept; `docker compose down -v` erases it.

![Architecture](src/main/resources/static/architecture.svg)

The **Developer** page at http://localhost:8096/developer.html shows how it works and how fast it is.

## Test
```bash
mvn test
```
Needs Docker running, because the tests use a real PostgreSQL.

## What each person can do
| Person | Can do |
|---|---|
| Office | Add students and teachers, record fees and salaries, post notices to the school or a class, read feedback, give new passwords, mark people as left |
| Teacher | Take attendance, enter marks and post notices for their own class, see their salary payments |
| Parent | See attendance, marks and fees for each of their children, read notices, send feedback |
| Student | See their own attendance, marks, fees and notices |

## What keeps it safe
| Part | How |
|---|---|
| Sign-in | bcrypt passwords, with a five-minute lock after five wrong tries |
| Access | Every page checks the role and whether the record belongs to that person |
| Attendance | One row per student per day, so saving twice counts once |
| Fees | Each payment is kept, cannot go over the fee, and is recorded once even if the form is sent twice |
| Data | Values are passed separately from the SQL, with foreign keys and checks in the database |

## How it works
Browser → Spring MVC and Thymeleaf pages → services → PostgreSQL. Flyway creates the tables in `src/main/resources/db/migration`.

- New people get a temporary password, shown to the office once, and must change it when they first sign in.
- Changing a password or marking someone as left ends their open sessions at once.
- The pages work without JavaScript.

## Limits
- It keeps records of fees and salaries. It does not move money.
- It sends no email or text messages, so forgotten passwords go through the office.
- Classes and subjects come from the demo data; there is no page to add them yet.
- A student stays in one class. Moving up a year is not built.
