# Connectly development rules

- Verify Git is initialized before editing. Create a separate branch for each phase, such as `phase-2-auth`.
- Review the staged diff and commit each completed step. Stage only intended files. Keep unrelated user changes intact.
- Supply the database password only through the process environment. Never write its value to files, including local configuration, examples, logs or scripts. Use an environment variable reference without a password fallback.
- Review every pom.xml diff before committing. Check dependency and plugin additions, versions, scopes and their purpose.
- Merge to main only after the phase quality gate passes. Run applicable project checks and report results. If the gate is unclear or blocked, leave the branch unmerged.
