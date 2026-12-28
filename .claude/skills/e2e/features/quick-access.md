# Quick access

Every way in starts recording with one tap. None may start one by itself later, for example when Ogma is opened from Recents.

Begin at `restart + tap "Your ideas" + tap "Backup and shortcuts"`.

### Q1 Add the widget
`tap "Add the widget" + tap "Add to home screen" + home + see "Record an idea"`
**Expect** A dark green orb with Ogham strokes on the home screen. A launcher that can't do this gets the message "Touch and hold your home screen…".

Installing a newer build keeps the widget. `fresh` removes it, as clearing an app's data always does.

### Q2 Record from the widget
`home + tap "Record an idea" + see "Tap the orb to finish" + tap Discard`

### Q3 Add the tile
`tap "Add the Quick Settings tile" + tap "Add tile"`
**Expect** Android offers the tile "Record idea". Asking again later shows "The tile is already in Quick Settings".

### Q4 Record from the tile
`home + shell "cmd statusbar click-tile app.ogma/.RecordTile" + see "Tap the orb to finish" + tap Discard`

### Q5 Record from the app icon
`home + hold Ogma + tap "Record an idea" + see "Tap the orb to finish" + tap Discard`
Ogma's icon must be on the home screen, otherwise swipe up to the list of apps first. The widget has the same description, so check with `texts` that the icon's menu opened.

### Q6 Nothing records by itself
After Q2: `home + shell "input keyevent KEYCODE_APP_SWITCH" + wait 1.5 + shot recents`, then `point` on Ogma's card, and `gone "Tap the orb to finish"`. Do the same with `restart`.
**Expect** Ogma opens without recording.

### Q7 A second tap does not cut a recording off
`home + tap "Record an idea" + wait 2 + home + tap "Record an idea" + see "Tap the orb to finish"`
**Expect** The same recording goes on, its clock is not back at zero.
