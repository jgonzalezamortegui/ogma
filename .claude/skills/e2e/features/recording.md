# Recording

A recording is saved before anything is asked about it. It goes on when the app is left or the phone is locked. An emulator without a microphone records silence, which is enough here.

"The orb" is `Record` on the first screen and the list, `Finish recording` while recording.

### R1 First start asks for the microphone
`fresh ask + open + tap Record + texts`
**Expect** Android asks to record audio, then about notifications. After allowing the microphone the recording starts, whatever is answered about notifications.

### R2 Microphone denied
`fresh ask + open + tap Record + tap "Don’t allow" + tap "Don’t allow" + see "Ogma needs the microphone"`
**Expect** A message with a `Settings` button. No recording starts and nothing crashes. The apostrophe in Android's button is a curly one.

### R3 Record, pause, resume, finish
`fresh + open + tap Record + see "Tap the orb to finish" + tap Pause + see Paused + tap Resume + tap "Finish recording" + see "Where does this belong?"`
**Expect** The clock stops while paused. The sheet says the recording is saved and offers `A new idea` and `Decide later`.

### R4 Decide later keeps it in the Inbox
After R3: `tap "Decide later" + see Inbox + see "1 note"`

### R5 Put it into a new idea at once
Record again, then `tap "A new idea" + see "Name this idea"`
**Expect** The page of a new idea opens with the recording on it.

### R6 Record into an open idea
On an idea's page: `tap "Record into this idea" + wait 1 + tap "Finish recording" + gone "Where does this belong?"`
**Expect** The recording is the first note of that page. Nothing is asked.

### R7 Discard and undo
`restart + tap Record + wait 1 + tap Discard + see "Recording discarded" + tap Undo + see "Where does this belong?"`
**Expect** Undo brings it back as a saved recording. Without undo nothing is left in the Inbox.

### R8 Too short
On the first screen `shell "input tap 540 1000; sleep 0.15; input tap 540 1000" + see "That was too short to keep"`, with the middle of the orb as position.
**Expect** The message, and no new note.

### R9 It goes on in the background
`restart + tap Record + wait 1 + home + notification Listening + shell "cmd statusbar expand-notifications" + wait 1.5 + shot shade`
**Expect** A notification with a running clock, `Pause` and `Finish`, and Android's green microphone sign.

The running clock keeps Android from listing the shade, so tap its buttons with `point`, using positions from the screenshot. After Pause: `notification Paused`. After Finish: `shell "cmd statusbar collapse" + open + see "Where does this belong?"`. The notification is gone and the length includes the time in the background.

### R10 It goes on while locked
`tap Record + shell "input keyevent KEYCODE_SLEEP" + wait 3 + shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard" + see "Tap the orb to finish" + tap "Finish recording" + texts`
**Expect** The length includes the locked seconds.

### R11 Rescue after a crash
`tap Record + wait 3 + shell "run-as app.ogma sh -c 'kill -9 \$(pidof app.ogma)'" + open + tap "Your ideas" + see Inbox`
**Expect** The Inbox has the recording with about 3 seconds. `run-as` needs the debug build.
