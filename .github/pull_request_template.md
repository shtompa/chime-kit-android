## Summary
<!-- What changed and why? Link related issues if any. -->

## Type of Change
- [ ] `feat`: New feature
- [ ] `fix`: Bug fix
- [ ] `refactor`: Code change with no behavior change
- [ ] `perf`: Performance improvement
- [ ] `test`: Tests only
- [ ] `docs`: Documentation only
- [ ] `chore` / `ci` / `build`: Tooling, dependencies, workflows, or config

## Quality Checklist
- [ ] PR title follows Conventional Commits (`<type>(<optional-scope>): <summary>`).
- [ ] Changes are scoped to a single logical task.
- [ ] Unit tests added or updated where behavior changed.
- [ ] Relevant Gradle checks pass (`testDebugUnitTest`, `lintDebug`, `assembleRelease` / `assembleDebug`).
- [ ] Public API changes are documented in KDoc / `README.md`.

## Security Checklist
- [ ] No secrets, API keys, tokens, keystores, or credentials introduced.
- [ ] Any new dependencies are necessary, reputable, and declared in `gradle/libs.versions.toml`.
- [ ] Any GitHub Actions changes use minimal `permissions`, SHA-pinned actions, and avoid script injection.
- [ ] Input validation, permissions, and Android component exports (if touched) follow least privilege.
