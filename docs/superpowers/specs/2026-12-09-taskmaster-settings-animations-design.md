# TaskMaster 2.0: Settings, key safety, help guide, animations, rename

Date: 2026-12-09. This builds on `2026-12-08-highlighter-redesign-design.md`, the Highlighter look and features on branch `feat/highlighter`.

## Intent

The owner, Neel Bane, plans to share the app with other people, so it has to be easy for them to set up and safe to use. Today the Settings page holds two text boxes and three status lines. Most behaviour is fixed in code, and the app feels stiff.

This version does five things:
- Turns those fixed behaviours into settings.
- Keeps the Gemini key from being seen or copied.
- Adds a child-simple guide for getting a free key.
- Adds smooth, Highlighter-style animations.
- Renames the app to TaskMaster, with a copyright line.

## Goals

- **Settings page:** rebuilt as five Highlighter cards (You, Alarms & reminders, Phone permissions, AI, Your data) plus a footer. Every change saves immediately, with no Save button.
- **Gemini key safety:**
  - Once saved, the key is never shown, never loaded into an editable field, and cannot be copied. The box shows dots and the word "saved".
  - There is no show/hide button.
  - A new key enters only through **Paste new key**, which reads the clipboard and then clears it.
- **Help guide screen,** "Get a free key":
  - Seven numbered steps in very simple words, understandable by a young child.
  - An **Open Google AI Studio** button.
  - A warning to keep the key secret.
- **Per-task AI switch:** a clear **Let AI rate this task** switch in the task editor replaces the hidden "Auto" spinner entry.
- **Animations:**
  - Buttons and cards press down into their shadow.
  - A ticked task slides into Done.
  - Screens slide and fade.
  - Popups and dialogs scale in.
  - Everything respects the phone's animation setting.
- **Rename to TaskMaster:** launcher label, home title and help text. Version 2.0. The Settings footer reads "TaskMaster · Version 2.0 · © 2026 Neel Bane. All rights reserved."

## Non-goals

- No setting to turn AI off for the whole app. The owner declined it, because the per-task switch covers this.
- No ™ or ® marks. The © line is enough. "Taskmaster" is already used by other products, which matters only if this is ever put on the Play Store.
- No cloud sync or accounts. Backup is a file the user keeps.
- No change to the Android applicationId (`com.printapp.questlist`). Changing it would install as a separate app and lose existing data.
- No AndroidX or new libraries.

## Anti-goals

- The Gemini key appearing anywhere: on screen, in a copy, in a backup file, or in logs.
- A restore that leaves orphan alarms, or alarms missing for restored tasks.
- A restore that silently replaces data without a clear warning.
- Animations that feel slow (anything over about 250ms for feedback), that ignore "Remove animations", or that break the Recents protection, lock gate or alarm flows.
- Settings that don't take effect until a restart.

## Constraints

- Same project, toolchain and rules as before:
  - Plain Views and XML.
  - minSdk 29, targetSdk 37.
  - Text no smaller than 11sp.
  - Colours from the theme attrs only.
  - Java sources in pure ASCII, using `\uXXXX` escapes for symbols.
- All settings live in SharedPreferences `settings`.
- Work continues on branch `feat/highlighter`, so a single pull request ("TaskMaster 2.0") covers the redesign and this. (Claude's call; the PR has not been opened yet.)

## Approaches considered

1. **Extend the existing screens and code (chosen).** The Settings layout is rebuilt with the existing drawables. Reminder constants become prefs read in one place. Animations use platform `StateListAnimator`, selector fades and window animation styles. This needs no new dependencies.
2. **Android's PreferenceScreen framework.** Rejected. The non-deprecated version is AndroidX-only, and the deprecated platform one can't take the Highlighter look without heavy theming.
3. **A physics animation library** (e.g. AndroidX DynamicAnimation). Rejected because it needs AndroidX, and platform interpolators look the same at these durations.

## Design

### Settings and defaults (SharedPreferences `settings`)

| Key | Type | Default | Used by |
|---|---|---|---|
| `user_name` | string | "" | Home rank card label |
| `theme` | `light`/`dark`/`auto` | migrated (see below) | `Look` |
| `rem_day` | bool | true | slot 0 (24 h notice) |
| `rem_early` | bool | true | slot 1 |
| `rem_early_min` | int: 15, 30, 60, 120 | 60 | slot 1 lead time |
| `rem_due` | bool | true | slot 2 |
| `rem_overdue` | bool | true | slot 3 |
| `rem_overdue_min` | int: minute of the day | 540 (9:00) | slot 3 time |
| `snooze_min` | int: 5, 10, 15 | 10 | snooze |
| `ring_sec` | int: 60, 120, 300 | 120 | `setTimeoutAfter` |
| `due_default_min` | int: minute of the day | 1080 (18:00) | editor time picker |
| `ai_private_locked` | bool | true | Rating |
| `gemini_key`, `gemini_model` | string | unchanged | Rating |

- **Theme migration:** if `theme` is missing, write `dark` when the old `dark` key is true, otherwise `light`.
- **`auto` theme:** follows the phone's night mode. Night-mode changes already recreate activities, because no `configChanges` are declared.
- **The ☾/☀ top-bar toggle:** sets `theme` to the opposite of what is currently showing.
- **When an alarm setting changes:** call `Reminders.rescheduleAll` straight away.

### Reminder logic (pure, JVM-tested)

- `Reminders.Config` holds:
  - `boolean day, early, due, overdue`
  - `int earlyMin, overdueMin, snoozeMin, ringSec`
- It is read from prefs by `Reminders.config(Context)`.
- `Reminders.slots(long dueAt, long now, Config c)`:
  - returns only enabled slots whose trigger time is in the future
  - slot 1's trigger is `dueAt - earlyMin`
- `Reminders.nextOverdue(long now, ZoneId zone, int minuteOfDay)` replaces the fixed 09:00.
- Slot 3 is scheduled only if `overdue` is on.
- Snooze uses `snoozeMin`, and the ring timeout uses `ringSec * 1000`.
- The existing tests are updated to the new signatures. New tests cover:
  - each toggle off
  - each lead time
  - a custom overdue minute
  - the 15-min lead with a task due in 20 min, which gives slots 1 and 2

### Gemini key handling

The key area is a TextView, not an EditText. When a key is saved it shows `"•" x16 + " saved"`. When there is no key it shows "No key yet". Long-press and selection are disabled.

**Paste new key:**
1. Read the clipboard's first item as text and trim it.
2. If it is empty, show the toast "Copy your key first".
3. Otherwise save it to `gemini_key`.
4. Clear the clipboard: `clearPrimaryClip`, on API 28 and up.
5. Show the toast "Key saved".

If the pasted text doesn't start with `AIza`, still save it, but show "This doesn't look like a Gemini key — tap Test key to check".

**Other buttons:**
- **Test key:** a background call to `Gemini.rate` on a tiny dummy task. The result shows as the line "✓ Key works" in ink, or "✗ Didn't work — check the key and your internet" in late-text. The test never logs the key.
- **Remove:** asks for confirmation, then clears `gemini_key`.

**Model picker:** a row whose chip opens a dialog with a text field, pre-filled with the current model and a "Reset to default" option.

**Keep locked sections private:**
- When this is on, `Rating.rateAsync` skips tasks in locked sections. They stay unrated and the user sets the values.
- New tasks in a locked section start with the AI switch off.

### Per-task AI switch (task editor)

The spinner loses its "Auto" entry and becomes a plain 1–5 difficulty picker. A **Let AI rate this task** switch, with the subtitle "Off = you pick XP and priority", sits above the difficulty spinner and the priority dots.

**Default state:**
- New task: ON. It is OFF if the section is locked and `ai_private_locked` is on.
- Existing task: ON only if the task is still unrated.

**While editing:**
- Tapping a priority dot or changing the difficulty turns the switch OFF.
- Turning it ON again leaves the picked values visible but marks the task for AI.

**On save, keeping every existing rule** (fresh re-read, prevDue, cancel and sync, lock gate, FLAG_SECURE):
- **Switch ON:** save with `unrated = true` and rate.
  - A new task uses the shown values (difficulty 2, priority 2 unless picked).
  - An existing task keeps its fresh DB values until the AI replies.
- **Switch OFF:** save the picked difficulty with `unrated = false`.
  - Priority is written only for a new task, or if the user changed the dots. This is the existing guard.

The switch state is saved and restored on rotation.

**Locked section with `ai_private_locked` on:** the switch is off and disabled, with the subtitle "AI is off for locked sections (Settings)". Saving always uses `unrated = false`. A task already unrated in such a section shows "?" until the user picks values. Without this, the switch could claim the AI will rate the task while Rating skips it.

### Help guide screen (`KeyHelpActivity`)

The screen is reached from "How do I get a free key? ›" in Settings. It uses top_bar with a back button and the title "Get a free key".

The intro line reads: "A key lets TaskMaster ask Google's AI how hard each task is. It's free and takes about 2 minutes."

Steps, each in a numbered yellow circle:
1. Tap the yellow button below. It opens Google's key page.
2. Sign in with your Google account. That's the one you use for Gmail or YouTube.
3. If it shows rules to agree to, tick the boxes and tap **Continue**.
4. Tap the blue button **Create API key**.
5. A long secret code shows up. Tap **Copy**.
6. Come back to TaskMaster. In Settings, tap **Paste new key**.
7. Tap **Test key**. A ✓ tick means it works!

The **Open Google AI Studio** button (`bg_button_primary`) fires an `ACTION_VIEW` intent to `https://aistudio.google.com/apikey`. If no browser can handle it, a toast shows the link.

The warning box, with a late-stroke outline, reads: "**Keep it secret.** Your key is like a password. Don't send it to anyone."

The builder checks the current URL and button wording on Google AI Studio while building, and adjusts the wording of steps 3–5 to match.

### Backup and restore (codec is pure and JVM-tested)

`BackupCodec.encode(List<Section>, List<Task>, Map<String,Object> settings) -> String` produces JSON:

```
{ "app": "TaskMaster", "format": 1, "exportedAt": <ms>,
  "sections": [ ... ], "tasks": [ ... ], "settings": { ... } }
```

- Sections include `pw_hash` and `pw_salt`, so locks survive a restore.
- Tasks include every column, deleted rows included, so XP is kept.
- Settings include every key above except `gemini_key`. `sort_*` keys are included.

`BackupCodec.decode(String) -> Backup`, or it throws `IllegalArgumentException` with a plain message if the input is not a TaskMaster backup, or is a newer format.

**Back up:** uses the system save dialog (`ACTION_CREATE_DOCUMENT`, `application/json`). The default name is `TaskMaster-backup-YYYY-MM-DD.json`. It writes the file on a background thread, then shows "Backup saved".

**Restore:**
1. Use `ACTION_OPEN_DOCUMENT`, then read and decode the file. If it is invalid, show the message and change nothing.
2. Show a confirm dialog: "Replace everything on this phone with this backup? This can't be undone."
3. In one DB transaction:
   - `Reminders.cancel` every current task.
   - Delete all tasks and sections.
   - Insert the backup rows with their original ids.
   - Write the settings.
4. Clear the unlocked-sections set, call `Reminders.rescheduleAll`, and show "Restored".

**Tests:**
- Round trip: encode then decode gives equal data.
- The key is never present, even when it is in the settings map passed in.
- Wrong `app` or a higher `format` throws.
- Deleted done tasks keep their XP.

### Theme resolve (pure, tested)

`Look.resolveDark(String theme, boolean systemNight) -> boolean`.

### Animations

All of these use platform APIs only. Durations follow the phone's animator and transition scales automatically, so "Remove animations" disables them.

- **Press, the "sink into shadow" effect:**
  - Every `bg_button_primary`, chip, alarm button and the task and section cards get a selector drawable. The pressed state draws the face moved 4dp onto the shadow position, with the shadow layer hidden.
  - The selector uses `enterFadeDuration` 90ms and `exitFadeDuration` 120ms.
  - The view's text and content move with it through a `StateListAnimator` (`press_sink.xml`): translationX and translationY go to 4dp in 90ms when pressed, and back in 120ms with a decelerate interpolator.
- **Ticking a task:**
  - The row fades to 0 and moves down 12dp over 180ms, then the list refreshes and the XP bar animates as now.
  - Unticking simply refreshes.
  - A tick that comes from outside the screen (the `App.dataChanged` path) does not animate.
- **Screen transitions:** the theme `android:windowAnimationStyle` uses enter = fade plus a 24dp slide-in from the right, and exit = fade, at 200ms with a decelerate interpolator. Back reverses it.
- **Sort popup and dialogs:**
  - The popup uses `setAnimationStyle` with scale from 0.92 plus a fade, 150ms in and 100ms out.
  - AlertDialogs get the same feel through the theme's dialog window animations.
- **XP bar:** keeps its existing fill animation.
- **Level-up and rank-up:** the rank dialog scales in through the dialog animation above. Nothing extra is needed.

### Rename and version

- The app label is `TaskMaster`: the manifest `android:label` and the home top-bar title.
- `versionName` becomes `2.0` and `versionCode` becomes `2`.
- The APK is built as `TaskMaster.apk`, and the old `QuestList.apk` is removed from the repo.
- The rank title "Task Master" stays as it is.

### Settings screen layout

The layout matches the approved mockup:
- top_bar with back and the title "Settings", then a ScrollView with these cards:
  - **You:** name, plus Theme as a segmented Light/Dark/Auto control.
  - **Alarms & reminders:**
    - day-before notice: switch
    - early alarm: lead-time chip plus switch
    - alarm at due time: switch
    - daily overdue nudge: time chip plus switch
    - snooze length: chip
    - ring for: chip
    - default due time: chip
  - **Phone permissions:** "✓ OK", or a red "Fix ›" pill that opens the system screen, as today.
  - **AI (Gemini):** the key area and its three buttons, the "How do I get a free key? ›" link, Model, and Keep locked sections private.
  - **Your data:** Back up and Restore.
- The footer is the TaskMaster wordmark with a highlight, then "Version 2.0", then "© 2026 Neel Bane. All rights reserved."
- The switches are a small custom Highlighter switch: ink outline, yellow when on. A `Switch` with custom thumb and track drawables is fine.
- Chips open small choice dialogs, or the time picker for time values.
- Rows are at least 48dp tall, and every control has a content description.

## Left to the builder

- Exact drawables for the switch and the pressed states.
- The precise window-animation XML.
- Whether chips open AlertDialog single-choice lists or a PopupWindow. Either is fine if it is styled and animated as above.
- Verifying the AI Studio URL and button names, and adjusting steps 3–5.
