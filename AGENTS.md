# School management: notes for AI coding agents

Spring Boot 4, Thymeleaf, Spring Security, JdbcClient and PostgreSQL. Server-made pages, almost no JavaScript. See README.md.

## Commands
```bash
./start.sh     # database on port 5439, app on http://localhost:8096 with made-up data
mvn test       # needs Docker
./stop.sh      # stops the app, then its database; deletes nothing
```

## Where things are
`src/main/java/dev/school/`
- `Accounts` sign-in, passwords, locking. `Security` who may open which address. `WebRules` ends old sessions
- `People` students, parents, teachers, classes. `Classroom` attendance and marks. `Money` fees and salaries. `Board` notices and feedback
- `OfficePages`, `ClassPages`, `FamilyPages`, `SharedPages` the pages for each role. `PageBasics` shows problems
- `DemoData` the made-up school, only when `school.demo` is true (the `local` profile)

`src/main/resources/`: `templates/parts/layout.html` is around every page, `static/app.css` is all the styling

## Rules
- Never join typed text into SQL. Use parameters.
- `Security` checks the role only. Services must also check that the record belongs to the person. Answer "not found", never "not yours".
- A teacher's class comes from who is signed in, never from the form.
- Throw `Problem` for something the person can fix; its message is shown to them. Everything saved with it is undone.
- Money is whole rupees. Lock the student row before checking what is still due.
- Do not edit an applied migration. Add `V2__...sql`.
- No inline scripts or styles: the content security policy blocks them.
- Use made-up people only, never real records.
- The demo password is public, so the `local` profile must stay on 127.0.0.1.
- Design: Apple style (system font, Apple greys, one purple accent, 44px targets, light and dark). Colours are variables at the top of `app.css`.
- The Developer page (`static/developer.html`) shows measured numbers from `docs/measure.py`. Change them only by measuring again.
