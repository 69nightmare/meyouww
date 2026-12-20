# Resuming work

Read the Current resume state in `docs/CODEX_CHECKPOINT.md` first when continuing
this task; consult its reference sections only as needed. If
`.git/CODEX_RELEASE_STATE.md` exists, read it for the latest workflow IDs and
publication outcome (kept outside commits to avoid triggering another APK build).
Check the working tree and remote branches before acting on its saved status;
the owner may update GitHub between sessions.

Honor the user's supplied RTK instructions: prefix shell commands with `rtk`.
Keep UI work separate from backend behavior and preserve the owner's v0.13 logic.

## Publishing Meyouww updates

For completed, user-requested Meyouww updates, publish directly after the release
checks pass. Skip a separate chat confirmation unless the user asks for a preview,
a private build or a hold. Use the project's existing signing and upgrade checks.
If GitHub requires the owner's review, share the exact run link. Verify the public
release and its download before reporting publication.
