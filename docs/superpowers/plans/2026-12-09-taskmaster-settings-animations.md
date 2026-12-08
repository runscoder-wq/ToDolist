# TaskMaster 2.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship TaskMaster 2.0 with:
- a full Settings page, including configurable reminders, a theme mode and backup/restore
- a Gemini key that can't be seen or copied, plus a child-simple guide for getting one
- a per-task AI switch
- Highlighter press and transition animations
- the rename to TaskMaster with a © Neel Bane line

**Architecture:** Pure logic stays JVM-tested:
- `Reminders.Config`, `slots`, `nextOverdue`
- `Look.resolveDark`
- `BackupCodec`

Android glue reads prefs through one helper per area. The Settings screen is rebuilt in the existing Highlighter drawables. Animations use platform selectors with fades, `StateListAnimator` and window animation styles.

**Tech Stack:** Java, plain Views and XML, minSdk 29, targetSdk 37. JUnit 4 and org.json are test-only. No AndroidX.

**Spec:** `docs/superpowers/specs/2026-12-09-taskmaster-settings-animations-design.md` (binding). It builds on `2026-12-08-highlighter-redesign-design.md`.

## Global Constraints

- Project `C:\Users\runsc\PrintApp\todo`, branch `feat/highlighter`. Build and test with `.\gradlew.bat testDebugUnitTest assembleDebug`. The applicationId stays `com.printapp.questlist`.
- Plain Views and XML only. No AndroidX and no runtime third-party libraries.
- Colours come only from theme attrs: `qlBg`, `qlInk`, `qlMuted`, `qlYellow`, `qlHeaderHi`, `qlLateStroke`, `qlLateText`, `qlOnYellow`. Text on yellow uses `qlOnYellow`.
- Text is at least 11sp. Touch targets are at least 48dp. Every control has a contentDescription.
- Java sources stay pure ASCII, with `\uXXXX` escapes for symbols. All files are valid UTF-8. Keep each file's line endings.
- All prefs live in `Rating.prefs(context)`, which is SharedPreferences `"settings"`. Keys and defaults:

  | Key | Default |
  |---|---|
  | `user_name` | `""` |
  | `theme` | `light`, `dark` or `auto` (migrated) |
  | `rem_day` | true |
  | `rem_early` | true |
  | `rem_early_min` | 60 (options 15, 30, 60, 120) |
  | `rem_due` | true |
  | `rem_overdue` | true |
  | `rem_overdue_min` | 540 |
  | `snooze_min` | 10 (options 5, 10, 15) |
  | `ring_sec` | 120 (options 60, 120, 300) |
  | `due_default_min` | 1080 |
  | `ai_private_locked` | true |
  | `gemini_key` | unchanged |
  | `gemini_model` | unchanged |
- The Gemini key is never put in an EditText, never shown, never logged and never written to a backup.
- Copyright text, exactly: `© 2026 Neel Bane. All rights reserved.` Written in Java as `"\u00a9 2026 Neel Bane. All rights reserved."`.
- App name `TaskMaster`, versionName `2.0`, versionCode `2`.
- These must not break: alarms, snooze, Mark done and `App.dataChanged`, the lock gate and FLAG_SECURE, `Reminders.sync`/`cancel` on writes, soft-delete XP, the sort popup dismiss, and rank celebration.
- Commit messages end with a blank line, then `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Review Focus

1. **Early alarm lead longer than the time left.** Example: a 2 h lead with the task due in 90 min. Slot 1 is skipped and slot 2 still fires. Test: `ReminderTest.leadLongerThanRemainingSkipsEarly`.
2. **Restoring a backup from a newer app version, or a random JSON file.** It shows a clear message and changes nothing. Tests: `BackupCodecTest.newerFormatRejected` and `BackupCodecTest.notOurFileRejected`.
3. **A settings map that contains `gemini_key` passed to encode.** The key is absent from the output. Test: `BackupCodecTest.keyNeverExported`.
4. **An existing user with `dark=true` and no `theme` key.** They stay dark after the update. Test: `LookTest.migratesOldDarkFlag`.
5. **Turning an alarm type off in Settings while alarms are already scheduled.** The already-scheduled ones are cancelled at once through `rescheduleAll`, which cancels slots 0–3 first. There's a manual check in Task 8's checklist. Each `schedule` call already cancels 0–3 before setting.

---

### Task 1: Configurable reminders

**Files:**
- Modify: `app/src/main/java/com/printapp/questlist/Reminders.java`, `ReminderReceiver.java`
- Test: `app/src/test/java/com/printapp/questlist/ReminderTest.java`

**Interfaces:**
- Produces:
  - `Reminders.Config`, a final class with public final fields `boolean day, early, due, overdue` and `int earlyMin, overdueMin, snoozeMin, ringSec`, plus a constructor in that order.
  - `Reminders.Config.DEFAULT`, which is (true, true, true, true, 60, 540, 10, 120).
  - `Reminders.config(Context) -> Config`, read from prefs with the defaults.
  - `Reminders.slots(long dueAt, long now, Config c) -> List<long[]>`.
  - `Reminders.nextOverdue(long now, ZoneId zone, int minuteOfDay) -> long`.
- Remove the old two-argument and three-argument overloads, and update every caller.

- [ ] **Step 1:** Update ReminderTest.
  - Change every existing call to the new signatures, using `Config.DEFAULT` and minute 540. The expected values stay the same.
  - Add these tests:

```java
@Test public void dayOffSkipsSlot0() { Reminders.Config c = new Reminders.Config(false,true,true,true,60,540,10,120);
    for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(0, s[0]); assertEquals(2, Reminders.slots(48*H, 0, c).size()); }
@Test public void earlyOffSkipsSlot1() { Reminders.Config c = new Reminders.Config(true,false,true,true,60,540,10,120);
    for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(1, s[0]); }
@Test public void dueOffSkipsSlot2() { Reminders.Config c = new Reminders.Config(true,true,false,true,60,540,10,120);
    for (long[] s : Reminders.slots(48*H, 0, c)) assertNotEquals(2, s[0]); }
@Test public void lead15Min() { Reminders.Config c = new Reminders.Config(true,true,true,true,15,540,10,120);
    List<long[]> s = Reminders.slots(20*60_000L, 0, c); assertEquals(2, s.size()); assertEquals(1, s.get(0)[0]); assertEquals(5*60_000L, s.get(0)[1]); }
@Test public void leadLongerThanRemainingSkipsEarly() { Reminders.Config c = new Reminders.Config(true,true,true,true,120,540,10,120);
    List<long[]> s = Reminders.slots(90*60_000L, 0, c); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); }
@Test public void customOverdueTime() { ZoneId z = ZoneId.of("Asia/Kolkata");
    long at10 = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
    assertEquals(ZonedDateTime.of(2026,12,12,20,30,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at10, z, 20*60+30)); }
```

- [ ] **Step 2:** Run `.\gradlew.bat testDebugUnitTest`. Expected: compile failure.
- [ ] **Step 3:** Implement. Then wire everything to `config(c)`:
  - `schedule` uses `slots(dueAt, now, cfg)`, and adds slot 3 only if `cfg.overdue`, at `nextOverdue(now, zone, cfg.overdueMin)`.
  - In `ReminderReceiver`, slot 3 re-arms only if `cfg.overdue`, at `cfg.overdueMin`. After slot 2, slot 3 is scheduled only if `cfg.overdue`.
  - Snooze in `act` uses `cfg.snoozeMin`.
  - `ring` uses `setTimeoutAfter(cfg.ringSec * 1000L)`.
- [ ] **Step 4:** Run the tests. Expected: all pass, with ReminderTest at 15.
- [ ] **Step 5:** Commit with message `feat: configurable reminders, lead time, snooze and ring length`.

### Task 2: Theme mode (light/dark/auto)

**Files:**
- Modify: `Look.java`, `BaseActivity.java`
- Test: `app/src/test/java/com/printapp/questlist/LookTest.java`

**Interfaces:**
- Produces:
  - `Look.resolveDark(String theme, boolean systemNight) -> boolean`, where `"dark"` is true, `"auto"` is systemNight, and anything else is false.
  - `Look.migrate(String theme, boolean oldDark) -> String`, which returns `theme` if it isn't null, otherwise `"dark"` or `"light"`.
  - `Look.themeMode(Context) -> String`, which reads the prefs, migrates and persists on first read.
  - `Look.setThemeMode(Activity, String)`, which saves and then calls `recreate()`.
  - `Look.isDark(Context)`, which now resolves through `themeMode` and the system night flag from `Configuration.uiMode`.
  - `Look.toggle(Activity)`, which sets the opposite of the current `isDark` as an explicit `light` or `dark`.

- [ ] **Step 1:** Write LookTest.

```java
@Test public void resolve() { assertTrue(Look.resolveDark("dark", false)); assertFalse(Look.resolveDark("light", true));
    assertTrue(Look.resolveDark("auto", true)); assertFalse(Look.resolveDark("auto", false)); assertFalse(Look.resolveDark(null, true)); }
@Test public void migratesOldDarkFlag() { assertEquals("dark", Look.migrate(null, true)); assertEquals("light", Look.migrate(null, false)); assertEquals("auto", Look.migrate("auto", true)); }
```

- [ ] **Step 2:** Run the tests and confirm they fail, then implement.
  - BaseActivity's recreate-on-resume check still compares `isDark`, so `auto` follows the phone.
  - A night-mode change already relaunches activities.
- [ ] **Step 3:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: pass.
- [ ] **Step 4:** Commit with message `feat: light/dark/auto theme mode with migration`.

### Task 3: Backup codec

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/BackupCodec.java`
- Test: `app/src/test/java/com/printapp/questlist/BackupCodecTest.java`

**Interfaces:**
- Consumes: `Section` (id, name, position, pwHash, pwSalt) and `Task`, with all public fields including `priority`, `deleted` and `xpAwarded`.
- Produces:
  - `BackupCodec.FORMAT = 1`.
  - `BackupCodec.encode(List<Section>, List<Task>, Map<String,?> settings, long exportedAt) -> String`. It drops the `gemini_key` key and any key starting with `gemini_key`.
  - `BackupCodec.decode(String json) -> BackupCodec.Backup`, with public final `List<Section> sections`, `List<Task> tasks` and `Map<String,Object> settings`.
  - `decode` throws `IllegalArgumentException` with these messages:
    - `"This isn't a TaskMaster backup."` when the JSON is invalid or `app != "TaskMaster"`
    - `"This backup is from a newer TaskMaster. Update the app first."` when `format > FORMAT`
- JSON shape: `{app, format, exportedAt, sections:[{id,name,position,pwHash,pwSalt}], tasks:[{id,sectionId,title,notes,difficulty,xp,priority,dueAt,doneAt,xpAwarded,deleted,unrated,createdAt}], settings:{...}}`. Null `Long` and `String` values are written as JSON null. Settings values are booleans, ints and strings.

- [ ] **Step 1:** Write the tests.
  - `roundTrip`: two sections, one of them locked, and three tasks, including a deleted done task, a null dueAt and priority 3. After encode then decode, every field is equal.
  - `keyNeverExported`: the settings contain `gemini_key="AIzaSECRET"`, and the output does not contain `"AIzaSECRET"`.
  - `notOurFileRejected`: `"{\"app\":\"Other\"}"` and `"not json"` both throw with the exact message.
  - `newerFormatRejected`: `format: 2` throws with the exact message.
  - `settingsTypesSurvive`: a boolean, an int and a string all round-trip.
- [ ] **Step 2:** Run the tests and confirm they fail, implement with `org.json`, then run them again and confirm they pass.
- [ ] **Step 3:** Commit with message `feat: backup codec without the API key`.

### Task 4: Settings screen, key handling and backup/restore wiring

**Files:**
- Modify:
  - `res/layout/activity_settings.xml`: a full rebuild inside a ScrollView
  - `SettingsActivity.java`: rewrite
  - `Db.java`, adding:
    - `allSections() -> List<Section>`
    - `allTasksForBackup() -> List<Task>`, which includes deleted tasks
    - `replaceAll(List<Section>, List<Task>)`, one transaction that deletes everything and inserts the given rows with their ids
  - `MainActivity.java`: the rank-card label uses `user_name`
- Create:
  - `res/drawable/switch_track.xml` and `switch_thumb.xml`: the Highlighter switch, with an ink outline and a yellow track when on
  - `res/layout/settings_row.xml`, if helpful

**Interfaces:**
- Consumes:
  - `Reminders.config` and `rescheduleAll` (Task 1)
  - `Look.themeMode/setThemeMode` (Task 2)
  - `BackupCodec` (Task 3)
  - `Gemini.rate`, `Rating.prefs` and `Rating.model`
- Produces:
  - The prefs keys listed in Global Constraints.
  - A "How do I get a free key? ›" row that starts `KeyHelpActivity`. Task 5 creates that activity. Until then, guard the start with a class-exists check, or land Task 5 first. Builder's call: create an empty stub `KeyHelpActivity` in this task and register it in the manifest.

- [ ] **Step 1: Layout.** Use top_bar with `bar_back` visible, the title "Settings", and `bar_add` hidden. The cards are:
  - **YOU:** a Name row whose chip opens a text dialog, and a Theme row with a segmented Light / Dark / Auto control.
  - **ALARMS & REMINDERS:**
    - Day-before notice: switch.
    - Early alarm: a chip showing "15 min", "30 min", "1 h" or "2 h", plus a switch.
    - Alarm at due time: switch.
    - Daily overdue nudge: a time chip that opens TimePickerDialog, plus a switch.
    - Snooze length: chip.
    - Ring for: chip, showing "1 min", "2 min" or "5 min".
    - Default due time: a time chip.

    Any change here calls `Reminders.rescheduleAll(this)`.
  - **PHONE PERMISSIONS:** the three existing checks, shown as "✓ OK" in ink or a "Fix ›" pill with `qlLateText` as the background and `qlBg` as the text. The intents stay the same.
  - **AI (GEMINI):**
    - The key TextView (id `key_status`) shows 16× `\u2022` + " saved", or "No key yet". It is not selectable and not long-clickable.
    - Three buttons:
      - `paste_key`, on yellow. It reads `ClipboardManager.getPrimaryClip()` item 0 with `coerceToText`, trims it, and saves to `gemini_key`. If the result is empty, show the toast "Copy your key first". It then calls `clearPrimaryClip()` and shows "Key saved", or the AIza warning from the spec.
      - `test_key`. It calls `Gemini.rate(key, model, "Test", "", null, now)` on a background thread, then shows the line "✓ Key works" or "✗ Didn't work — check the key and your internet". It is guarded against a finished activity.
      - `remove_key`. It confirms, then clears the key.
    - The help link row.
    - A Model row whose chip opens a text dialog with a "Reset to default" option.
    - Keep locked sections private: switch.
  - **YOUR DATA:**
    - Back up uses `ACTION_CREATE_DOCUMENT`, type `application/json`, with the title `TaskMaster-backup-<yyyy-MM-dd>.json`.
    - Restore uses `ACTION_OPEN_DOCUMENT`.
  - **Footer:**
    - "TaskMaster" with `bg_highlight`.
    - "Version " + versionName, read from PackageManager.
    - The © line, exactly as given in Global Constraints.
- [ ] **Step 2: Backup and restore.**
  - Do the IO on a background thread with `startActivityForResult` / `onActivityResult`. That is acceptable here because there's no AndroidX.
  - **Back up:** encode `Db.allSections()`, `Db.allTasksForBackup()` and every pref except `gemini_key`, write it to the chosen URI, then toast "Backup saved".
  - **Restore:**
    1. Read and decode the file. If it fails, show the exception message in a dialog and change nothing.
    2. Confirm with the exact text "Replace everything on this phone with this backup? This can't be undone."
    3. Call `Reminders.cancel` for every current task.
    4. Call `Db.replaceAll`.
    5. Write the settings back with the right types, never touching `gemini_key`.
    6. Clear the unlocked set. Add `App.clearUnlocked()` as package-visible if needed.
    7. Call `Reminders.rescheduleAll`.
    8. Toast "Restored".
- [ ] **Step 3:** Home's rank card label reads `"<NAME>'S RANK"` in uppercase when `user_name` is non-blank. A name ending in "s" gives `"<NAME>' RANK"`. Otherwise it reads `"YOUR RANK"`.
- [ ] **Step 4:** Build with `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: pass.
- [ ] **Step 5:** Commit with message `feat: TaskMaster settings page, safe key handling, backup and restore`.

### Task 5: Key help guide

**Files:**
- Create or replace the stub: `KeyHelpActivity.java` and `res/layout/activity_key_help.xml`. It is registered in the manifest with `exported=false`.

- [ ] **Step 1:** Verify the current Google AI Studio API-key URL and the button wording, either by looking it up online or with your best current knowledge, and note which in the report. The default URL is `https://aistudio.google.com/apikey`.
- [ ] **Step 2:** Build the screen from the spec's text:
  - the intro
  - 7 steps in numbered yellow circles, 15sp text
  - the "Open Google AI Studio ›" button, which sends `ACTION_VIEW` to the URL, or shows a toast with the URL if `ActivityNotFoundException` is thrown
  - the warning box with a late-stroke outline

  Adjust steps 3–5 only if the real page differs.
- [ ] **Step 3:** Build, then commit with message `feat: child-simple guide for getting a Gemini key`.

### Task 6: Per-task AI switch and private locked sections

**Files:**
- Modify: `TaskEditActivity.java`, `res/layout/activity_task_edit.xml`, `Rating.java`

**Interfaces:**
- Consumes: the `ai_private_locked` pref, `Reminders.locked(Db, Task)` and the switch drawables from Task 4.

- [ ] **Step 1:** Change the spinner to 1–5 only, removing `AUTO`. Add the switch `ai_switch`, "Let AI rate this task", with the subtitle "Off = you pick XP and priority", above the difficulty spinner and dots.
- [ ] **Step 2:** Set the switch's default state:
  - **New task:** on. It is off and disabled if the section is locked and `ai_private_locked` is set, with the subtitle "AI is off for locked sections (Settings)".
  - **Existing task:** set from `task.unrated`, except that a private locked section is off and disabled.
- [ ] **Step 3:** Handle changes while editing:
  - Picking a difficulty or tapping a dot turns the switch off.
  - The switch state is saved and restored in `onSaveInstanceState` as `ai_on`.
- [ ] **Step 4:** Save, keeping the fresh re-read, `prevDue`, cancel and `afterTaskChanged`, the deleted-meanwhile path, the lock gate and FLAG_SECURE:
  - **Switch on:** `t.unrated = true`, and `rateIt = true`. A new task gets difficulty and priority from the picker, which defaults to 2 and 2. An existing task keeps its fresh DB difficulty, and its priority only changes if the user changed the dots.
  - **Switch off:** `t.difficulty = picked`. Priority changes only when `old == null || priority != task.priority`. `t.unrated = false`.
- [ ] **Step 5:** In `Rating.rateAsync`, return early if `ai_private_locked` is set and the task's section is locked. Load the section with `Db.getSection` on the background thread, before calling Gemini.
- [ ] **Step 6:** Build, then commit with message `feat: per-task AI switch and private locked sections`.

### Task 7: Animations

**Files:**
- Create:
  - `res/animator/press_sink.xml`: a StateListAnimator. Pressed sets translationX and translationY to 4dp over 90ms with decelerate. Default returns to 0 over 120ms with decelerate.
  - `res/anim/screen_in.xml` and `screen_out.xml`: fade plus a 24dp horizontal slide, 200ms, decelerate.
  - `res/anim/pop_in.xml` and `pop_out.xml`: scale from 0.92 plus fade, 150ms in and 100ms out.
  - `res/values/anim_styles.xml`: a window animation style for activities and one for dialogs or popups.
- Modify:
  - `bg_button_primary`, `bg_chip`, `bg_card` and `bg_card_late`: become selectors. The pressed item draws the face at the shadow position, with a 4dp top/left inset and no shadow layer. Default is the current layer-list. Set `enterFadeDuration="90"` and `exitFadeDuration="120"`.
  - Both themes in `app.xml`: `android:windowAnimationStyle` and the dialog window animations.
  - `SectionActivity`: the sort popup's `setAnimationStyle`, and the tick animation.
  - Every layout or code that uses those drawables on a clickable view: apply `press_sink`. That covers row_task, row_section, the alarm buttons, the Settings chips and buttons, the editor save button and Home's "+ NEW SECTION".

- [ ] **Step 1:** Create the press selectors and `press_sink`, and apply them. A view whose drawable is a selector needs `android:clickable` or an `OnClickListener` to get the pressed state, so list rows already qualify.
- [ ] **Step 2:** Add the window and dialog animations to both themes. Set them on the sort popup.
- [ ] **Step 3:** Add the tick animation in `SectionActivity.toggle`.
  - When the user ticks a box, animate the row view: alpha to 0 and translationY to 12dp over 180ms. In `withEndAction`, call the existing `setDone`, sync, refresh and `syncXp` sequence.
  - Untick and `App.dataChanged` refreshes don't animate.
  - Guard against the activity finishing, and against double taps by disabling the checkbox during the animation.
- [ ] **Step 4:** Build. Self-review:
  - no hand-rolled timers
  - durations are ≤ 200ms for feedback
  - nothing animates the window on the lock-screen AlarmActivity in a way that delays its buttons
- [ ] **Step 5:** Commit with message `feat: Highlighter press, tick, screen and popup animations`.

### Task 8: Rename, version and APK

**Files:**
- Modify:
  - `AndroidManifest.xml`: `android:label="TaskMaster"`
  - `app/build.gradle.kts`: versionCode 2, versionName "2.0"
  - `MainActivity.java`: top-bar title "TaskMaster"
  - `settings.gradle.kts`: `rootProject.name = "TaskMaster"`
  - Any other user-visible "Quest List" string. Grep for it in `app/src/main`.
- Delete: `QuestList.apk`.
- Create: `TaskMaster.apk`.

- [ ] **Step 1:** Rename everything listed. Run `git grep -n "Quest List"` over `app/`. The expected result is no matches.
- [ ] **Step 2:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Copy `app/build/outputs/apk/debug/app-debug.apk` to `TaskMaster.apk`, then run `git rm QuestList.apk`.
- [ ] **Step 3:** Commit with message `chore: rename to TaskMaster 2.0 and rebuild APK`.
- [ ] **Step 4: Owner checklist.**
  1. Install over the current app. Your tasks, XP, locks and theme are still there, and the launcher says TaskMaster.
  2. In Settings, set the early alarm to 15 min and make a task due in 20 min. It rings 5 min from now and again at the due time. Turn "Alarm at due time" off, and the at-due alarm doesn't ring.
  3. Snooze is 5 min after you set it to 5. The alarm stops ringing after 1 min when "Ring for" is 1 min.
  4. Paste your key. The box shows only dots, a long-press does nothing, and the clipboard is empty afterwards. "Test key" shows ✓.
  5. Open "How do I get a free key?" and follow it. The button opens Google AI Studio.
  6. Make a backup, add a task, then restore. The added task is gone, and everything else is back with the alarms re-set. Your key is still set and was not in the file.
  7. In the editor, turn "Let AI rate this task" off and pick values. They stick. In a locked section with privacy on, the switch is greyed out.
  8. Tap buttons and cards: they sink into their shadow. Ticking a task slides it into Done. With the phone's "Remove animations" on, everything is instant.
  9. Theme set to Auto follows the phone's dark mode.
