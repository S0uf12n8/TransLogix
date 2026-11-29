# Contributing

## Workflow
1. `git checkout main; git pull`
2. `git checkout -b <type>/<module>-<short-description>` (example: `fix/rh-conge-chevauchement`)
3. Commit small and often. Run `.\mvnw.cmd -B verify` (see [Tests](#tests)), then `git push -u origin <branch>`
4. Open a pull request (`gh pr create`) and fill in the template: "What changed", "How to test", linked issue
5. Wait for the green `build` check and 1 approval from another member, then merge

Never push to `main`. It is protected: 1 approval, green `build` check, stale approvals are dismissed
when you push again.

Merge method: **squash** by default. Use a **merge commit** when several people committed on the branch and
each author must stay visible in the history.

## Branch names
`feature/...`, `fix/...`, `docs/...`, `chore/...`, `test/...`, with the module first when there is one:
`feature/comptable-persistance`, `fix/dispatcher-persistance`.

## Commit messages (Conventional Commits)
`<type>(<module>): <what changed>` with type in: feat, fix, docs, chore, test, refactor, and module in:
admin, auth, chauffeur, comptable, dispatcher, rh, shell, securite.
Examples: `feat(dispatcher): save vehicles in MySQL`, `fix(rh): re-check overlap when approving a leave`

## Architecture rules
- `controller → service → dao (interface) → dao/jdbc | dao/memory`. A controller never calls a DAO.
- Business rules live in the services, and each rule has a test.
- DAOs and services are created **only** in `AppContext`, with the pattern
  `PERSISTANCE.connexion().<XDao>map(JdbcXDao::new).orElseGet(InMemoryXDao::new)`.
- Only `fxml/common/shell.fxml` has the sidebar. Role pages must not duplicate it.

## Database
- MySQL 8 runs in Docker: `docker compose up -d db`. Host port **3307**
  (`jdbc:mysql://localhost:3307/translogix_db`, user `translogix_user`, password `translogix_pass`).
- There are no migration files. The whole schema is `src/main/resources/db/schema.sql`, applied at every
  start-up, so every statement must be replayable: `CREATE TABLE IF NOT EXISTS`, never `DROP`.
- Adding a table means changing 3 files in the same pull request:
  1. `schema.sql`: the new `CREATE TABLE IF NOT EXISTS`, after the tables it references;
  2. `ConnexionBaseTest`: the expected number of tables;
  3. the `prete()` method of the JDBC test base (`BaseDeTest`, or `BaseRhTest` for RH): a `DELETE FROM`
     for the new table, children before parents.
- Several branches change these shared files (`AppContext.java`, `schema.sql`, `ConnexionBaseTest`).
  The second one to merge rebases on `main` and fixes the count. Ask the lead before touching
  `AppContext.java`, `pom.xml`, `schema.sql` or `.github/`.

## Tests
- `.\mvnw.cmd -B verify` must end with `BUILD SUCCESS`. It is the same command the CI runs.
- Without `DB_URL` the JDBC tests are **skipped**, not passed. Before pushing a DAO or schema change, run
  them against the Docker database:
  ```powershell
  docker compose up -d db
  $env:DB_URL = "jdbc:mysql://localhost:3307/translogix_db"
  $env:DB_USER = "translogix_user"
  $env:DB_PASSWORD = "translogix_pass"
  .\mvnw.cmd -B verify
  ```
- The JDBC tests **empty the tables** of the database `DB_URL` points to. Never point it at a database with
  data you want to keep.
- Never delete or `@Disabled` a failing test to make the build green: fix the code or ask.

## Review rules
- Nobody merges their own pull request without an approval, the lead included.
- Review within 24 hours. Be specific, ask questions, suggest changes.
- A pull request with a failing `build` check is never merged.
