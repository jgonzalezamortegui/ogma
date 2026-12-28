# From speech to words

Whisper runs on the phone and writes in the language that was spoken. Recordings are worked through newest first, one at a time.

An emulator can't be spoken to, so `sample NAME` makes a backup with real speech, one recording in English and one in Spanish. Restoring it queues both. Use a new NAME for each run.

### T1 Both languages
`fresh + open + tap "Your ideas" + tap "Backup and shortcuts" + sample a + tap "Restore a backup" + pick sample-a.zip + see "Added 3 ideas and 5 notes." + back + see "A lamp that slowly gets brighter" 60 + see "Una caminata por el barrio" 60`
**Expect** The Inbox shows the English sentence and "Historias del barrio" the Spanish one, neither translated. An emulator takes about 5 to 20 seconds for each.

### T2 The spell while it works
Restore another sample, `back + tap Inbox + shot spell1 + wait 1 + shot spell2`, while "Finding the words…" shows.
**Expect** Light runs along the voice line, its strokes change, sparks rise and the text shimmers. The two pictures differ. When the words arrive the line rests and the text is ordinary ink.

### T3 The spell on the sheet after recording
Record 3 seconds or more and finish: `shot sheet`
**Expect** The sheet "Where does this belong?" shows the same spell with "Saved. Finding the words…", until the words or the length appear.

### T4 Silence
Finish a recording on an emulator without a microphone and open its page.
**Expect** "No words heard. You can write here." and never invented words.

### T5 Interrupted, then tried again
Restore a sample and right after "Added" `shell "run-as app.ogma sh -c 'kill -9 \$(pidof app.ogma)'" + open + tap "Your ideas" + tap Inbox + see "The words couldn't be found" + tap "Try again" + see "A lamp that slowly gets brighter" 60`
**Expect** The recording being worked on says the words couldn't be found and offers `Try again` as soon as Ogma opens, never the spell with nobody at work. `Try again` starts at once. It doesn't retry by itself, so a recording that crashes the app can't do so forever. The other recording is written down without help. Its audio still plays in every case.

### T6 It goes on when the app is left
Restore a sample, `home + wait 40 + open + tap "Your ideas"`
**Expect** The words are there.

### T7 Build without the speech model
Needs a build made while `speech-model/` is empty, and a 190 MB download, so **only run it when asked**.
**Expect** A page with a recording offers the download and names its size. Nothing downloads before `Download` is tapped. Progress shows, the app stays usable, going offline says it will continue, and afterwards the recordings are written down.
