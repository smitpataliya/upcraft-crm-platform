# Common rules for every backend task given to the Antigravity Gemini model

Every prompt in `docs/plans/` named `..._gemini-prompt-*` tells the model to read this file first. The Claude session reviews what the model produces; these rules make that review short.

## Read first (in this order)
1. `D:\Upcraft\workspace\AGENTS.md` and the rules in `D:\Upcraft\workspace\.agents\rules\`: `critical-engineering-partner`, `terminal-commands`, `safe-commands`, `java-language`, `java-naming-structure`, `spring-layers`, `api-design`, `security-logging`, `spring-security`, `performance-scalability`, `database-entities`, `testing`, `definition-of-done`.
2. `upcraft-crm-platform\AGENTS.md` (project facts and run commands).
3. The documents named in your own prompt.

## Where you may work
- Only the files your prompt lists, plus your own short plan file in `upcraft-crm-platform\docs\plans\` (name it with today's date and the package id).
- **Never touch:** `frontend\`, `.env*`, any production env or config file, `docker-compose.yml`, `.github\` (unless your prompt names a file there), any other project, and any file under `src\main` or `src\test` that your prompt does not name. Other people may be changing those files right now.
- **Never edit an existing Flyway migration.** A schema change is always a new forward-only file with the next free number. Check the folder for the highest number before you name it, and say which number you took.

## Git, files and commands
- **Git:** read-only only (`status`, `diff`, `log`). Never `add`, `commit`, `push`, `checkout`, `stash` or anything else that writes. The owner commits.
- **No deletes and no terminal file writes** (`rm`, `Remove-Item`, `>`, `>>`, `Set-Content`). Create and change files with your editor tools only.
- **Commands:** one per call, no chaining, no `cmd /c`. From `upcraft-crm-platform\backend\`: `mvn compile`, `mvn test`, `mvn test -Dtest=<ClassName>`. `mvn test` needs Docker Desktop running (it starts a throwaway PostgreSQL 16 container). If Docker is not running, **stop and tell the owner**; do not skip, mock or weaken a database test.
- **Database:** never write to a database by hand and never run a migration by hand. Tests run migrations on Testcontainers only. For read-only questions about the schema use the `schema-lens` and `query-lens` tools if they are connected; if not, say so and read the migration files.
- No new dependency in `pom.xml`. If you think you need one, stop and ask.
- No secrets, tokens, passwords, personal data or real addresses in code, tests, logs, docs or your report. Use obvious fake values in tests.

## Code rules that apply to Java in this project
- Full descriptive names (`businessRepository`, not `repo`; `createInquiryRequestDTO`, not `req`). No single-letter variables except loop counters.
- A Javadoc comment above every new or changed class, method and test explaining what it is for.
- All imports at the top. No fully qualified names in code. No `*` imports.
- No magic numbers or strings: constants, enums or configuration properties.
- Controllers return DTOs, never entities. Constructor injection only.
- Tests: JUnit 5 and AssertJ like the existing tests; extend the existing test base classes (`AbstractCrmIntegrationTest` and the module `support` classes); name tests `method_condition_result`. Cover the failing path, not only the happy path.
- Minimal diff: change only the lines the task needs. Do not reformat or "tidy" other code.

## Truthfulness and the report you must end with
Never write "done", "works" or "passes" unless you ran the command in this chat. Your last message must contain:
1. **Files created or changed** (one line each, with the purpose).
2. **Commands you ran** with the real result (for example `mvn test`: `Tests run: 321, Failures: 0, Errors: 0, Skipped: 0`). Quote counts, do not round.
3. **What you did not run or could not verify**, and why.
4. **Decisions you took** that the prompt did not state, and the alternative you rejected.
5. **Anything surprising** you found in the code (a rule that differs from the prompt, a test that was already failing, a file you wanted to change but were not allowed to).
If your prompt's assumptions turn out to be wrong, **stop and report instead of working around it.**
