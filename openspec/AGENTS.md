# OpenSpec Workflow for AI Agents

This file configures AI agents to follow the OpenSpec spec-driven development workflow.

## When to Use OpenSpec

Always use OpenSpec when the user asks to:
- Add a new feature
- Modify existing functionality
- Fix a bug that changes behavior
- Refactor code with behavioral impact

Skip OpenSpec for:
- Purely cosmetic changes (typos, formatting)
- Adding comments or documentation
- Trivial config changes

## Workflow

### TL;DR Quick Reference

```
/opsx:new <change-id>    →  Create a change proposal
/opsx:continue           →  Generate the next artifact (proposal → specs → design → tasks)
/opsx:apply              →  Implement tasks one by one
/opsx:archive            →  Archive completed change
```

### Detailed Flow

1. **Create Change**: `/opsx:new <change-id>`
   - Creates `openspec/changes/<change-id>/` directory
   - Starts with `proposal.md`

2. **Fill Artifacts**: `/opsx:continue`
   - Generates next artifact in sequence:
     - `proposal.md` → Why this change, what it affects
     - `specs/*/spec.md` → Requirement deltas (SHALL/SHOULD/MAY)
     - `design.md` → Technical approach, trade-offs
     - `tasks.md` → Ordered implementation tasks

3. **Implement**: `/opsx:apply`
   - Reads `tasks.md`
   - Implements each task in order
   - Marks tasks complete as done

4. **Archive**: `/opsx:archive`
   - Merges spec deltas into `openspec/specs/`
   - Archives the change folder

## Project Context

This project is a Maven multi-module Spring Boot application.
See `openspec/project.md` for full project context.

## Spec Format

All specs in `openspec/specs/` use this format:

```markdown
# <Module Name>

## Requirements

### Requirement: <Title>
- The system SHALL <requirement>
- The system SHOULD <recommendation>
- The system MAY <optional>

#### Scenario: <Scenario name>
- GIVEN <precondition>
- WHEN <action>
- THEN <expected result>
```

## Change Proposal Format

```markdown
# Change: <Change Title>

## Why
<!-- Problem statement -->

## What Changes
<!-- High-level description -->

## Impact
- Affected specs: <!-- list -->
- Affected modules: <!-- list -->
```

## Rules

- NEVER skip the proposal step for feature-level changes
- Specs use RFC 2119 keywords: SHALL (mandatory), SHOULD (recommended), MAY (optional)
- One change = one folder under `openspec/changes/`
- Archive changes after merge to keep changes/ clean