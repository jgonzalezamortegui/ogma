# Backup

One file holds everything, recordings too. Restoring only adds what is missing.

Begin with the sample from T1, at `tap "Backup and shortcuts"`. Android's file picker starts in the last folder used; `pick` goes to Downloads if needed.

### B1 Save and restore everything
1. `tap "Back up everything" + tap SAVE + see "Saved." 20 + shell "ls -t /sdcard/Download"`. The first name is the new file.
2. `fresh + open + tap "Your ideas" + tap "Backup and shortcuts" + tap "Restore a backup" + pick "THE FILE" + see "Added" 20 + back + texts`

**Expect** The same ideas, order, colors, pins, words and lengths as before, and the recordings play. The Inbox keeps its color.

### B2 The same backup twice
Restore the file again: `see "Everything in that backup is already here."`
**Expect** Nothing doubles.

### B3 Restoring changes nothing you have
Change a title and the Inbox color, then restore B1's file.
**Expect** Both stay as you changed them.

### B4 A file that isn't a backup
`shell "echo hello > /sdcard/Download/not-a-backup.zip" + tap "Restore a backup" + pick not-a-backup.zip + see "isn't a complete Ogma backup"`
**Expect** That message, and every idea still there.

### B5 Save the words
`tap "Save the words" + tap SAVE + see "Saved." + shell "cat /sdcard/Download/*.md"`
**Expect** Markdown with a heading for each idea. A recording without words appears as "Recording" and its length.

### B6 Changing your mind
`tap "Back up everything" + wait 1 + back + see "Keep them safe"`
**Expect** No message and no file.

Remove only the files this run made from the emulator's Downloads.
