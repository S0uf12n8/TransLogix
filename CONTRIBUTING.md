# Contributing

## Workflow
One issue = one branch = one pull request. The branch name is written in the issue.
1. `git switch main; git pull`
2. `git switch -c <type>/<module>-<short-description>` (example: `fix/rh-conge-chevauchement`)
3. Commit after every step that works. Run `.\mvnw.cmd -B verify` (see [Tests](#tests)), then
   `git push -u origin <branch>`
4. Open a pull request (`gh pr create`) and fill in the template: "What changed", "How to test", the linked
   issue (`Closes #<n>`) and the last lines of `verify`, saying whether `DB_URL` was set
5. Wait for the green `build` check and 1 approval from another member, then merge
6. While you wait, keep your branch up to date: `git switch main; git pull; git switch <branch>; git merge main`

Never push to `main`. It is protected: 1 approval, green `build` check, stale approvals are dismissed
when you push again.

Never use GitHub's **Revert** button, `git push --force` or `git reset --hard` on shared work: they erase other
people's commits. If something looks wrong, stop and tell the lead. Committed work can always be recovered.

Keep pull requests small: about **400 changed lines** at most (FXML excluded). A bigger task is split into
several pull requests. Stuck for 30 minutes? Ask your pair or the lead.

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
- MySQL 8 runs in Docker: `docker compose up -d db`. Host port **3307**, user `translogix_user`, password
  `translogix_pass`. The container holds **two databases**:
  - `translogix_db`: the app's data (`jdbc:mysql://localhost:3307/translogix_db`);
  - `translogix_test`: emptied by every JDBC test run (`jdbc:mysql://localhost:3307/translogix_test`).
- **Container created before 4 Dec 2026?** It has no `translogix_test` yet. Create it once:
  ```powershell
  docker exec translogix-db mysql -uroot -proot_password -e "CREATE DATABASE IF NOT EXISTS translogix_test; GRANT ALL PRIVILEGES ON translogix_test.* TO 'translogix_user'@'%';"
  ```
- There are no migration files. The whole schema is `src/main/resources/db/schema.sql`, applied at every
  start-up, so every statement must be replayable: `CREATE TABLE IF NOT EXISTS`, never `DROP`.
- **Every table already exists** (13, parents before children). Moving a module to MySQL means wiring its JDBC DAO
  in `AppContext.java`, plus its tests: you do not add tables, and you do not change `schema.sql`,
  `ConnexionBaseTest` or `BaseDeTest`. If a column is missing or wrong, ask the lead.
- Ask the lead before touching `AppContext.java`, `pom.xml`, `schema.sql` or `.github/`.
- **Demo data.** The seed methods in `AppContext` (`semerClients`, `semerDispatcher`, `semerFactures`, ...) run at
  every start. When a module moves to MySQL, its seed must run **only into an empty table** (copy the first lines
  of `semerRh`). Otherwise the second start fails (duplicate ICE, overlapping missions, foreign keys).
- **Merge order** of the persistence work, because of the foreign keys: clients (#75) → vehicles and missions (#78)
  → invoices and payments (#76). The other pull requests can be merged in any order.

## Tests
- `.\mvnw.cmd -B verify` must end with `BUILD SUCCESS`. It is the same command the CI runs.
- Without `DB_URL` the JDBC tests are **skipped**, not passed. Before pushing a DAO or schema change, run
  them against the **test** database:
  ```powershell
  docker compose up -d db
  $env:DB_URL = "jdbc:mysql://localhost:3307/translogix_test"
  $env:DB_USER = "translogix_user"
  $env:DB_PASSWORD = "translogix_pass"
  .\mvnw.cmd -B verify
  ```
- The JDBC tests **empty every table**, so they refuse a database whose name does not end with `_test`: with
  `translogix_db` they fail with « DB_URL doit pointer vers une base de test ». To run the app afterwards, set
  `DB_URL` back to `translogix_db` (same PowerShell window), or open a new window.
- Never delete or `@Disabled` a failing test to make the build green: fix the code or ask.

## Definition of Done
A pull request is ready for review when:
- [ ] only the files of its issue changed;
- [ ] no new window, `Main` class, connection class, sidebar or dependency was added;
- [ ] `.\mvnw.cmd -B verify` ends with `BUILD SUCCESS` with `DB_URL` set, and the output is in the pull request;
- [ ] the app was started and the screen clicked through; with MySQL on, data survives a restart;
- [ ] every text shown to the user is in French, and screens, charts and exports show real data only.

## AI assistants
AI coding assistants are allowed. Your `AGENTS.md` instructions file stays on your machine (it is in
`.gitignore`): never commit it. You are responsible for every line you push: read each diff and run `verify`
yourself.

## Review rules
- Nobody merges their own pull request without an approval, the lead included.
- Review within 24 hours. Be specific, ask questions, suggest changes. The reviewer asks for changes; the author
  makes them on the same branch.
- A pull request with a failing `build` check is never merged.
