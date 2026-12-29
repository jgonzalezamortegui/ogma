---
name: e2e
description: Tests the running Ogma app on an Android emulator, feature by feature, the way a person uses it. Use when asked to run e2e or end-to-end tests, to check a change in the running app, to do a full check before sharing a build, or when a feature was added or changed and its e2e scenarios need updating.
---

# End-to-end tests

Unit tests catch mistakes in the code. These check that the app itself works: the files in `features/` list every feature, how to try it and what must happen. Claude does the steps with `device.py`, reads the screen and looks at screenshots.

## Rules

- **Only an emulator.** `device.py` refuses real phones, because a phone holds its owner's real notes. Never work around that.
- `fresh`, `uninstall` and restoring change what is in the emulator. If it holds anything other than samples, ask first.
- If a step does not match, look with `shot` before deciding. Say what was expected and what happened. A screen that changed on purpose means the file is outdated; anything else is a fault in the app. Never edit a scenario just to make it pass.
- Report scenarios you did not run as not run.

## Prepare

1. Have one emulator running, with Android 13 or newer: `emulator -avd NAME -no-snapshot-save` (`emulator -list-avds` shows the names). The files were written with a Google APIs image of Android 17 in English. Other versions name Android's own buttons differently.
2. Run `./gradlew :app:assembleDebug`. **Use the debug build.** The release build only has the speech engine for real phones, so on an Intel or AMD emulator every recording ends in "The words couldn't be found".
3. For transcription, the build needs the speech model in `speech-model/`, as the README explains. Downloading it is 190 MB, so ask first.
4. Then:

```
python .claude/skills/e2e/device.py install + fresh + open + see "Tap to speak"
```

`python .claude/skills/e2e/device.py help` lists every step. Steps joined with `+` run in order and stop at the first failure. Keep each command under a minute. `open` returns to the screen that was left; use `restart` when a scenario must begin on the first one. In the feature files, a line such as `tap Color + see Rose` means those steps.

## What to run

| File | Covers |
| --- | --- |
| [recording.md](features/recording.md) | First start, microphone, recording, pausing, discarding, background, rescue after a crash |
| [quick-access.md](features/quick-access.md) | Widget, Quick Settings tile, app shortcut |
| [transcription.md](features/transcription.md) | Words from speech, the spell, silence, trying again, model download |
| [melodies.md](features/melodies.md) | Notes from singing, harp and string, adjusting, MIDI |
| [ideas-list.md](features/ideas-list.md) | The list, hold actions, Inbox, search |
| [idea-page.md](features/idea-page.md) | Title, typed notes, keyboard, playing, moving, sharing, deleting |
| [backup.md](features/backup.md) | Backup, restore, saving the words, wrong files |
| [look-and-access.md](features/look-and-access.md) | Appearance, large text, animations off, updating the app |

- **After a change**: the files it touches, plus **smoke** below.
- **Everything**: all files in that order, when asked for a full run or before sharing a build.
- **Smoke**, about two minutes: R3, T1, M1, L2, P2, B1.

The scenarios of one emulator run one after another. End each file with `crashes`.

## Report

One table with scenario, result (passed, failed, not run) and a short note. For each failure add the steps to repeat it, what was expected, what happened and the screenshot's path. Put everything that was changed back: `motion on + text 1.0`.

## Keep it true

When a feature is added, changed or removed, update its file in the same change. A scenario has a code that is never reused, the steps, and **Expect** with what a person would notice. Leave out what a unit test already proves.
