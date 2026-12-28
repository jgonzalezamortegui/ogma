# Your ideas

One flowing list, not cards or buttons. The Inbox comes first when it has notes, then pinned ideas, then the rest with the newest first.

Begin with the sample from T1, on the list.

### L1 Empty
`fresh + open + tap "Your ideas" + see "Nothing carved yet"`

### L2 Hold an idea
`hold "Slow lamp" + see "Delete idea" + texts`
**Expect** `Color`, `Pin`, `Share` and `Delete idea` open under that row, inside the list. The last row's actions are not hidden behind the orb. Holding again closes them, holding another row moves them there.

### L3 Color and pin
`hold "Slow lamp" + tap Color + tap Gold + tap Pin + texts`
**Expect** The row's strokes turn gold. It moves up to the pinned ideas and says Pinned. Holding it now offers `Unpin`. Both are the same on its page.

### L4 Share
`hold "Slow lamp" + tap Share + texts`
**Expect** Android's share sheet with the title and every note as text. Leave with `back` and send nothing.

### L5 Delete and undo
`hold "Slow lamp" + tap "Delete idea" + see "Its notes are in the Inbox" + tap Undo + see "Slow lamp"`
**Expect** Without undo its notes are in the Inbox. With undo the idea returns with its notes, color and pin. An idea without notes only says "Idea deleted".

### L6 The Inbox has its own actions
`hold Inbox + tap Color + texts`
**Expect** `Color` and `Share` only, since it can't be pinned or deleted. The colors include `Plain`, which removes the color. The chosen one shows in the list and on its page.

### L7 Search
`tap "Search your words" + type barrio + gone "Night garden" + see "Historias del barrio" + type zzz + see "Nothing here says that." + tap Clear + see "Night garden"`
**Expect** Titles and the words of notes are searched, transcribed ones too, with the match marked. Accents and capitals don't matter.

### L8 New idea
`tap "New idea" + see "Name this idea" + tap Back`
**Expect** An idea left without a name and notes is not kept.

### L9 Back
`restart + tap "Your ideas" + tap "Slow lamp" + back + see "New idea" + back + see "Tap to speak"`
