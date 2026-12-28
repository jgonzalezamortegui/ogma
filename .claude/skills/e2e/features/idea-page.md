# An idea's page

A sheet of vellum with the title, the actions and the notes, newest first. Whatever is typed is saved by itself.

Begin with the sample from T1. `Delete` alone is a note's button, `Delete idea` the idea's.

### P1 Name it
`tap "New idea" + tap "Idea title" + type "Copper rain" + back + tap Back + see "Copper rain"`
**Expect** Without a name the idea takes its first words as title.

### P2 Write a note
`tap "Night garden" + tap "Write a note" + keyboard + type "Moths at dusk" + shot typing + back + see "Moths at dusk"`
**Expect** The new note is first and the keyboard opens by itself. The voice line spells the words in Ogham. The note is still there after `restart`.

### P3 Room to write
On a page with four or more notes, tap the text of the last one: `swipe up + swipe up + tap "Note text#last" + wait 1 + shot keyboard`
**Expect** The page reaches down to the keyboard with no dark band, and the orb is out of the way. The line being typed is visible. After `back` the orb returns.

### P4 Play
`tap "Historias del barrio" + tap "Play recording" + see "Pause recording" + tap "Pause recording" + see "Play recording"`
**Expect** The voice line fills as it plays. Tapping or dragging on the line moves to that place. At the end the button returns to play. Starting a recording stops it.

### P5 Correct the words
Tap a transcribed note, type, then `restart` and look again.
**Expect** The correction stays and is not replaced by a transcription.

### P6 Move a note
`tap Move + see "Where does this belong?" + tap "Leave it where it is" + tap Move + tap "Historias del barrio" + see "Historias del barrio"`
**Expect** The sheet shows the note and the other ideas with their number of notes. The first choice changes nothing. The second opens the other idea with the note on it. `A new idea` works too.

### P7 Share a note
`tap Share#2 + see "Sharing text"`
**Expect** Android's share sheet with that note only. `Share` without a number is the whole idea. Leave with `back` and send nothing.

### P8 Delete a note and undo
`tap Delete + see "Note deleted" + tap Undo`
**Expect** The note returns to its place, with its recording if it has one.

### P9 The idea's own actions
**Expect** Color, pin, share and delete work as in L3 to L5, and the page's ink takes the color. Deleting returns to the list. The Inbox's page has `Color` and `Share` only, and no title to edit.
