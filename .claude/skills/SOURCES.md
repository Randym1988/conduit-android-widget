# Vendored agent skills

Copied unmodified (byte-identical, verified with `diff -r`) from upstream
at the pinned commits below. To update, re-copy from a newer commit,
re-inspect scripts, and change the pin here.

| Upstream | Pinned commit | Licence | Installed |
|----------|---------------|---------|-----------|
| https://github.com/DietrichGebert/ponytail | `c01848810e995f356b91dfcf5d1d24fa8c5dda67` (v5.4.0) | MIT | `ponytail` (`skills/ponytail`) |
| https://github.com/obra/superpowers | `522986dabe61efd8bee711a6ffe30df679cf6195` (v7.1.0) | MIT | `brainstorming`, `writing-plans`, `executing-plans`, `test-driven-development`, `systematic-debugging`, `verification-before-completion`, `requesting-code-review`, `receiving-code-review` |
| https://github.com/BuilderIO/skills | `575d0376f8adf9bc87b2f5b1a18f3e2d3d7dde6d` | MIT | `agent-watchdog`, `plan-arbiter`, `read-the-damn-docs` |

Licence texts are in `_licenses/`.

## Dependency kept on purpose

`subagent-driven-development/scripts/` only (no `SKILL.md`, so it is not a
discoverable skill). `executing-plans` calls `sdd-workspace`, `sdd-repo`,
`task-brief` and `review-package` there by relative path.

## Deliberately not installed

- Ponytail plugin hooks, task board and webhook: they run Node on every
  session and prompt and write to `~/.config/ponytail/`. Only the
  `SKILL.md` is used; switch levels with `/ponytail lite|full|ultra`.
- Superpowers hooks and `using-superpowers`: its "invoke a skill at 1%
  chance, before any response" rule would override the simple/substantial
  routing in `CLAUDE.md`.
- `subagent-driven-development` (the skill), `dispatching-parallel-agents`:
  a fresh agent per task and review is the redundant-agent cost we avoid.
- `using-git-worktrees`, `finishing-a-development-branch`: they offer
  merge/PR/discard flows that conflict with the approval rules. Work stays
  on the session branch.
- `writing-skills`, `diagnosing-superpowers` and all other Builder.io skills.

## Inspection notes

- No skill makes network calls, installs packages or touches credentials.
- `brainstorming/scripts/` is an opt-in visual companion: a local server on
  127.0.0.1 that runs only if the skill offers it and the user accepts.
- `systematic-debugging/find-polluter.sh` is a test-bisecting helper.
- Builder.io `agents/openai.yaml` is Codex metadata, unused by Claude Code.
- Builder.io READMEs mention `npx @agent-native/skills`: not used.
