---
description: Project-wide coding rules and conventions
globs: "**/*.java,**/*.xml,**/*.yml,**/*.yaml"
---

# Practice Project - Development Rules

## Project Overview
- **Type**: Maven multi-module Spring Boot 2.7 project
- **Java Version**: 8
- **Package Root**: `meet`
- **Database**: MySQL 8.0 (production) / H2 (testing)
- **Build Tool**: Maven 3.9+ (wrapper: `./mvnw`)

## Module Structure
- `login-module`: User authentication module (register, login, password hashing)

## Code Conventions

### Package Naming
- Module root: `meet.<module-name>` (e.g., `meet.login`)
- Controller: `<root>.controller`
- Service: `<root>.service`
- DAO/Repository: `<root>.dao`
- Model/DTO: `<root>.model`
- Utility: `<root>.util`

### Spring Boot Conventions
- Use constructor injection (not `@Autowired` on fields)
- Controllers return `ApiResponse<T>` unified response
- DAO uses `JdbcTemplate` with `RowMapper`
- Password hashing: SHA-256 via `PasswordUtil`
- User ID generation: timestamp-based via `UserIdUtil`

### Testing
- Unit tests: JUnit 5 (`@Test`, `@BeforeEach`)
- Integration tests: `@SpringBootTest` with H2 in-memory database
- Test resources: `src/test/resources/application.yml` configures H2
- Always create `@SpringBootTest class XxxApplicationTests` for context loading

### Database
- Naming: snake_case for table/column names
- All tables must have `id` (PK), `created_at`, `updated_at`
- Use `IF NOT EXISTS` in schema.sql
- Test schema matching production schema (same DDL)

## Build & Run
```bash
# Build
./mvnw clean compile

# Test
./mvnw test

# Package
./mvnw clean package -DskipTests

# Run login-module
./mvnw -pl login-module spring-boot:run
```

## CI/CD
- GitHub Actions workflows in `.github/workflows/`
- `ci.yml`: build + test on push/PR
- `cd.yml`: package on tag push

## OpenSpec Spec-Driven Development

This project uses **OpenSpec** for spec-driven development. Before any feature work:

1. Follow the workflow defined in `openspec/AGENTS.md`
2. Check `openspec/specs/` for existing feature specs
3. Create changes in `openspec/changes/<change-id>/`

Quick commands:
```
/opsx:new <change-id>    → Create change proposal
/opsx:continue           → Generate next artifact
/opsx:apply              → Implement tasks
/opsx:archive            → Merge specs after merge
```

## Superpowers Skills

This project uses **Superpowers** skills for development discipline:

| Skill | File | Purpose |
|-------|------|---------|
| Brainstorming | `.cursor/skills/brainstorming.md` | Clarify requirements before coding |
| Writing Plans | `.cursor/skills/writing-plans.md` | Break down into verifiable tasks |
| TDD | `.cursor/skills/test-driven-development.md` | RED → GREEN → REFACTOR |
| Verification | `.cursor/skills/verification-before-completion.md` | Complete validation checklist |

### IF A SKILL APPLIES, YOU MUST USE IT

The Project Rules in `.harness/rules/README.md` take precedence over general rules.
Always verify against `.harness/rules/README.md` before claiming completion.