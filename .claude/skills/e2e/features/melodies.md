# Melodies

A recording can be a voice note or a melody. A melody isn't searched for words. Ogma finds its notes and how long each was held, plays them on a harp with a bowed string under it, and gives them away as MIDI. The text of a melody is only what the person writes.

An emulator can't be sung to, so `tune NAME` makes a backup with an idea called "Evening tune": one voice note of an imitated voice singing nine notes. Use a new NAME for each run.

Begin with `restart + tap "Your ideas" + tap "Backup and shortcuts" + tune a + tap "Restore a backup" + pick tune-a.zip + see "Added 1 idea and 1 note." + back + tap "Evening tune"`.

### M1 A voice note becomes a melody
`tap "Make it a melody" + see "Add details" + see Harp + wait 1 + shot melody`
**Expect** The voice line now shows nine notes: a notch where each begins, a bar as long as it was held, higher for higher notes. The last one is the longest. `Make it a voice note` turns it back and keeps the text.

### M2 Harp and voice
Take the position of the buttons from `shot melody`, since the tune is short: tap play, wait a second, tap `My voice`, wait a second, tap `Harp`.
**Expect** It goes on from the same place with the other sound. The flame rides along at the height of each note, and what was played is lit. Pause and touching the line work with both.
What it sounds like can't be judged here. That takes a person.

### M3 Adjust
`tap Adjust + see "9 notes found" + shot sliders`, then drag "String under the harp" and "Detail" with `shell "input swipe …"` while the harp plays.
**Expect** Playing goes on with the new sound after a moment. The notes on the line follow "Detail" while it is dragged. `Reset` appears, and takes both back. After `restart` the settings are the same as when they were left.

### M4 Details
`tap "Note text" + type "Chorus in D" + back + restart + tap "Your ideas" + see "Chorus in D"`
**Expect** The text stays and shows in the list. Nothing is ever added to it.

### M5 Share
`tap Share#2 + see "MIDI file" + see "Harp and string" + see "My voice" + tap "MIDI file" + see "Evening tune.mid" + back`
**Expect** Android's share sheet with a file named after the idea. `The text` is offered only when there is some. Send nothing.

### M6 Choose after recording
`restart + tap Record + wait 2 + tap "Finish recording" + tap Melody + see "Saved. Melody"`, then `swipe up` if needed and `tap "Decide later" + tap Inbox + see "No notes were found here"`
**Expect** `Voice note` is chosen until something else is tapped. An emulator without a microphone records silence, so there are no notes to find and only the voice can be played.

### M7 Recording silences the harp
`tap "Play recording" + tap "Record into this idea" + see "Tap the orb to finish" + tap Discard`
**Expect** The harp stops at once and doesn't start again.
