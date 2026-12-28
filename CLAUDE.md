# Ogma

An Android app, in Kotlin and Jetpack Compose, for catching ideas by voice. The README explains what it does, how to build it and how the modules are organized.

## Tests

Two kinds, for two questions:

- **Is the code right?** Unit tests, after every change: `./gradlew testDebugUnitTest :core:model:test`. With an emulator running, also `connectedDebugAndroidTest` for the modules you changed (`:feature:ideas`, `:core:database`, `:core:data`, `:core:transcription`).
- **Does the app work?** End-to-end tests on the emulator, with the `e2e` skill in [.claude/skills/e2e](.claude/skills/e2e/SKILL.md). Use it when asked for e2e tests, and for every change a person would notice. Its `features/` folder is also the list of everything Ogma can do and how it should behave.

When a feature is added, changed or removed, update its file in `.claude/skills/e2e/features/` in the same change.

## Rules

- Never run tests on a real phone or clear, uninstall or replace Ogma there. It holds real notes.
- Never commit signing keys, their passwords, the speech model or anyone's recordings.
- Ideas and recordings never leave the phone by themselves. The only download is the speech model, and only after the person agrees.
- Your ideas is an open list. Don't turn it into cards or buttons.
- Every animation needs a still version for people who turned animations off.
