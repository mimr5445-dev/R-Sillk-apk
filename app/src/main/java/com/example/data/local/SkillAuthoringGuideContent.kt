package com.example.data.local

/**
 * Generates the standalone Skill Authoring Guide that users can copy or download (MD / ZIP)
 * and give to any LLM or coding agent so it outputs a clean, R-Sillk-compatible Agent Skills bundle.
 */
object SkillAuthoringGuideContent {

    const val GUIDE_VERSION = "1.0.0"

    fun buildMarkdown(): String = """
# R-Sillk — Skill Authoring Guide for AI Agents (v$GUIDE_VERSION)

> Follow this specification strictly whenever asked to author, refactor, or package a skill for **R-Sillk** and compatible **Agent Skills** runtimes.
> Official reference: https://agentskills.io/specification

## 1. Core Architectural Rule (MANDATORY)

When creating a skill, you **MUST** output a standalone skill folder only — **NEVER** include Android app source code, Gradle files, repository maintenance instructions (`AGENT_GUIDE.md`, `CONTRIBUTING.md`), GitHub Actions workflows, or secrets.

### Default Output Structure

```text
skill-name/
├── SKILL.md            # REQUIRED — YAML frontmatter + concise actionable Markdown
├── skill.json          # OPTIONAL — R-Sillk organizational metadata (never replaces SKILL.md)
├── references/         # OPTIONAL — deep guides loaded only on demand
├── scripts/            # OPTIONAL — helper scripts (never auto-executed on import)
├── assets/             # OPTIONAL — templates, schemas, or static resources
├── examples/           # OPTIONAL — concrete request/output examples
└── tests/              # OPTIONAL — validation checklists and test cases
```

Only create optional folders when the skill actually needs them.

## 2. YAML Frontmatter Rules (`SKILL.md`)

Every `SKILL.md` file must start with valid YAML frontmatter delimited by `---`:

| Field | Required | Constraints |
| :--- | :--- | :--- |
| `name` | **Yes** | Max 64 chars. Lowercase ASCII `a-z`, digits `0-9`, and single hyphens `-`. No leading/trailing hyphen. Match parent folder name. |
| `description` | **Yes** | Max 1024 chars. Non-empty. Clearly state **what** the skill does and **when** an agent should trigger it. |
| `license` | No | License identifier (e.g., `MIT`, `Apache-2.0`). |
| `compatibility` | No | Max 500 chars. Environment requirements (tools, runtime, network). |
| `metadata` | No | Key-value string map (`author`, `version`, `language`, `title`, `subcategory`, `tags`). |
| `allowed-tools` | No (Experimental) | Space-separated list of pre-approved tools. Do not assume every runtime enforces this field. |

### Minimal Valid Example

```markdown
---
name: api-contract-review
description: Review REST or OpenAPI specifications for breaking changes, auth gaps, and error consistency. Use when asked to audit or review an API contract before implementation.
license: MIT
metadata:
  author: R-Sillk
  version: "1.0.0"
---

# Purpose
Identify breaking changes, missing validation, and inconsistent error envelopes in API specs.

# Instructions
## 1. Parse Contract
- **Task:** Inspect all endpoints, request schemas, response codes, and auth schemes.
- **Expected Output:** Structured inventory of routes and schema definitions.

## 2. Check Compatibility
- **Task:** Compare against previous contract version when supplied.
- **Conditional Branch:** If no prior version exists, skip diff checks and audit best practices only.

# Quality Control
- **Success Criteria:** Every reported issue cites the exact route path and field name.
```

## 3. Progressive Disclosure Principle

1. **Level 1 — Discovery (`name` + `description`):** Concise enough for fast routing.
2. **Level 2 — Activation (`SKILL.md` body):** Actionable steps, branching rules, tools, inputs/outputs, verification checks, and safety boundaries.
3. **Level 3 — Deep Material (`references/`, `scripts/`, `assets/`):** Move bulky checklists, code templates, or lengthy manuals out of `SKILL.md` and link them by exact relative path.

## 4. Recommended Markdown Sections

Use clean top-level `#` headings so R-Sillk maps them bidirectionally into the Visual Builder:

- `# Purpose` — main goal, desired outcomes, knowledge domain, assumptions, must-verify facts, approved sources, and what must not be invented.
- `# When to Use` — use cases, trigger phrases, activation conditions, **do not use when**, related skills, and prerequisites.
- `# Instructions` — numbered `##` steps with Task, Details, Required Inputs, Expected Output, Next Condition, Conditional Branch, Stop Conditions, and Potential Errors.
- `# Tools & Permissions` — tool name, purpose, inputs, expected output, side effects, approval requirements, failure recovery, and alternatives.
- `# Inputs & Outputs` — accepted formats, required/optional data, defaults, missing input handling, output type, structure, files, language, and completeness criteria.
- `# Quality Control` — success criteria, required tests, how to verify, must not ignore, completion conditions, and failure handling.
- `# Constraints & Safety` — prohibited actions, permission limits, sensitive data rules, privacy, priority instructions, approval gates, and untrusted content handling.
- `# Examples` — request, correct execution, correct result, incorrect result, and why.

## 5. Optional `skill.json` (R-Sillk Metadata)

```json
{
  "schemaVersion": 1,
  "id": "stable-uuid-or-slug",
  "name": "api-contract-review",
  "category": "programming",
  "tags": ["api", "openapi", "review"],
  "version": "1.0.0",
  "language": "en",
  "entryFile": "SKILL.md",
  "source": "agent-authored"
}
```

## 6. Quality & Security Checklist Before Delivery

- [ ] No hardcoded API keys, tokens, passwords, or private keys anywhere in the bundle.
- [ ] Every relative file reference (e.g., `references/guide.md`) actually exists in the folder.
- [ ] No generic filler ("do your best", "be helpful", "as appropriate").
- [ ] Clear stop conditions and measurable verification criteria are included.
- [ ] Folder name matches `name` in YAML frontmatter.
- [ ] No repository maintenance or app-build files were accidentally added.
""".trimIndent()
}
