# Quest List Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A native Java Android to-do APK with sections, Gemini-rated XP and levels, password-locked sections, and due-date notifications plus ringing alarms.

**Architecture:** One Gradle app module. Pure logic lives in four small classes that run on the JVM and are unit-tested: `Xp`, `Gemini` parser, `Lock`, `Reminders`. Android glue sits on top: a `Db` SQLiteOpenHelper, five Activities, an alarm receiver/service and a boot receiver.

**Tech Stack:** Java, Android Gradle Plugin 9.4.0, Gradle 9.6.0 wrapper, compileSdk/targetSdk 37, minSdk 29. Only platform APIs (SQLite, HttpURLConnection, org.json, AlarmManager). Test-only deps: JUnit 4, plus `org.json:json` so JSON parsing runs on the JVM.

**Spec:** `todo/docs/superpowers/specs/2026-12-08-todo-xp-design.md`

## Global Constraints

- Project root `C:\Users\runsc\PrintApp\todo`, package/applicationId `com.printapp.questlist`, app label "Quest List".
- Copy the toolchain from `C:\Users\runsc\PrintApp\converter`: `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `gradle.properties`, `local.properties` (SDK path). Use the same root `build.gradle.kts` plugin line and the same `settings.gradle.kts` repositories.
- No runtime third-party libraries. Plain Views + XML layouts, no AndroidX.
- XP = difficulty × 20; difficulty 1–5; fallback difficulty 2, marked unrated.
- Level n → n+1 costs 100 × n XP.
- Reminder slots: 0 = notification 24 h before, 1 = alarm 1 h before, 2 = alarm at due, 3 = daily 09:00 overdue notification. PendingIntent request code = `taskId * 10 + slot`.
- Default due time 18:00. Snooze 10 min. Ringing auto-stops after 2 min. Gemini timeout 8 s.
- Locked-section tasks never show their title outside the unlocked section screen. The replacement text is exactly: `A task in a locked section is due`.
- Password: PBKDF2WithHmacSHA256, 16-byte random salt, 120 000 iterations, 256-bit key, stored as Base64 in `section.pw_hash` / `section.pw_salt`.
- Gemini key and model name live in SharedPreferences `settings`, keys `gemini_key`, `gemini_model`.
- The folder is not under git yet. Task 1 runs `git init` in `todo/` so each task can commit.

## Review Focus

1. **A due time that's already close or past when saved** (e.g., due in 30 min): only future slots are scheduled, and the at-due alarm still rings. Test: `ReminderTest.dueIn30MinSchedulesOnlyDueAlarm`.
2. **Gemini answers with chatter** ("Difficulty: 4", "3.", "7", ""): take the first digit only if it's 1–5, otherwise treat it as failed and use the fallback. Test: `GeminiTest.*`.
3. **Exactly hitting a level boundary** (100 XP total): shows level 2 with 0/200, not level 1 with 100/100. Test: `XpTest.exactBoundaryLevelsUp`.
4. **Editing, completing or deleting a task**: its old alarms are cancelled, so no ghost alarm rings for a finished task. Request codes are deterministic and unique per slot. Test: `ReminderTest.requestCodesUniquePerSlot`. Manual check in Task 8.
5. **Overdue across midnight/DST**: the next 09:00 is computed in the phone's zone. Test: `ReminderTest.nextOverdueIsNext9am`.

---

### Task 1: Project scaffold + XP math

**Files:**
- Create: `todo/settings.gradle.kts`, `todo/build.gradle.kts`, `todo/app/build.gradle.kts`, `todo/.gitignore` (`build/`, `.gradle/`, `local.properties`)
- Copy: wrapper files, `gradle.properties`, `local.properties` from `converter/`
- Create: `todo/app/src/main/AndroidManifest.xml` (empty app with launcher `MainActivity` that just shows "Quest List")
- Create: `todo/app/src/main/java/com/printapp/questlist/Xp.java`, `MainActivity.java`
- Test: `todo/app/src/test/java/com/printapp/questlist/XpTest.java`

**Interfaces:**
- Produces: `Xp.forDifficulty(int d) -> int`; `Xp.levelOf(int totalXp) -> Xp.Level` with public final fields `int level, into, needed`.

- [ ] **Step 1:** Scaffold the project. `app/build.gradle.kts` follows the converter's, with the new namespace/applicationId, plus `dependencies { testImplementation("junit:junit:4.13.2"); testImplementation("org.json:json:20250517") }` (builder: use the latest available org.json).
- [ ] **Step 2: Write failing test**

```java
@Test public void xpPerDifficulty() { assertEquals(20, Xp.forDifficulty(1)); assertEquals(100, Xp.forDifficulty(5)); }
@Test public void zeroXpIsLevel1() { Xp.Level l = Xp.levelOf(0); assertEquals(1, l.level); assertEquals(0, l.into); assertEquals(100, l.needed); }
@Test public void exactBoundaryLevelsUp() { Xp.Level l = Xp.levelOf(100); assertEquals(2, l.level); assertEquals(0, l.into); assertEquals(200, l.needed); }
@Test public void midLevel3() { Xp.Level l = Xp.levelOf(350); assertEquals(3, l.level); assertEquals(50, l.into); assertEquals(300, l.needed); }
```

- [ ] **Step 3:** Run `.\gradlew.bat testDebugUnitTest` in `todo/`. Expected: compile FAIL (no `Xp`).
- [ ] **Step 4:** Implement `Xp`. For `levelOf`: start at L=1, and while `xp >= 100*L`, subtract `100*L` and increment L.
- [ ] **Step 5:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, 4 tests pass.
- [ ] **Step 6:** `git init`, `git add -A`, `git commit -m "feat: scaffold Quest List and XP math"`

### Task 2: Gemini difficulty rating

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/Gemini.java`
- Modify: manifest, add `<uses-permission android:name="android.permission.INTERNET"/>`
- Test: `app/src/test/java/com/printapp/questlist/GeminiTest.java`

**Interfaces:**
- Produces: `Gemini.parseDifficulty(String responseJson) -> int` (1–5, or -1). `Gemini.rate(String key, String model, String title, String notes) -> int` (1–5, or -1 on any failure; blocking, so call it off the main thread). `Gemini.DEFAULT_MODEL` constant (builder: set it to the current free-tier Flash model name).

- [ ] **Step 1: Write failing tests.** Helper `wrap(text)` builds `{"candidates":[{"content":{"parts":[{"text":TEXT}]}}]}`.

```java
@Test public void plainDigit() { assertEquals(3, Gemini.parseDifficulty(wrap("3"))); }
@Test public void chatterTakesFirstDigit() { assertEquals(4, Gemini.parseDifficulty(wrap("Difficulty: 4"))); }
@Test public void outOfRangeFails() { assertEquals(-1, Gemini.parseDifficulty(wrap("7"))); }
@Test public void emptyTextFails() { assertEquals(-1, Gemini.parseDifficulty(wrap(""))); }
@Test public void notJsonFails() { assertEquals(-1, Gemini.parseDifficulty("<html>quota</html>")); }
@Test public void noCandidatesFails() { assertEquals(-1, Gemini.parseDifficulty("{}")); }
```

- [ ] **Step 2:** Run the tests. Expected: FAIL to compile.
- [ ] **Step 3:** Implement. `parseDifficulty` catches every exception and returns -1. `rate` POSTs to `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent` with header `x-goog-api-key: {key}` (never put the key in the URL). Connect/read timeout 8000 ms. Prompt: "Rate how hard this to-do task is from 1 (trivial, minutes) to 5 (major, days of effort). Reply with one digit only.\nTask: {title}\nNotes: {notes}". On non-200 or an exception, return -1. If key is blank, return -1 without a network call.
- [ ] **Step 4:** Run the tests. Expected: PASS.
- [ ] **Step 5:** Commit `feat: Gemini difficulty rating`.

### Task 3: Password hashing

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/Lock.java`
- Test: `app/src/test/java/com/printapp/questlist/LockTest.java`

**Interfaces:**
- Produces: `Lock.newSalt() -> String` (Base64). `Lock.hash(String password, String saltB64) -> String` (Base64). `Lock.verify(String password, String saltB64, String hashB64) -> boolean`, compared with `MessageDigest.isEqual`. Use `java.util.Base64`, which is available at minSdk 29.

- [ ] **Step 1: Write failing tests:** `rightPasswordVerifies`, `wrongPasswordFails`, `sameSaltSameHash`, and `differentSaltsDifferentHash` (two `newSalt()` hashes of "pw" are not equal).
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement with the Global Constraints parameters.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Commit `feat: section password hashing`.

### Task 4: Reminder timing logic

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/Reminders.java` (pure static methods in this task; Android scheduling is added in Task 8)
- Test: `app/src/test/java/com/printapp/questlist/ReminderTest.java`

**Interfaces:**
- Produces:
  - `Reminders.slots(long dueAt, long now) -> java.util.List<long[]>`, each `{slot, triggerAtMillis}` for slots 0–2 whose trigger is after `now`. Empty if `dueAt <= now`.
  - `Reminders.requestCode(long taskId, int slot) -> int`, which is `(int)(taskId * 10 + slot)`.
  - `Reminders.nextOverdue(long now, java.time.ZoneId zone) -> long`, the next 09:00 strictly after `now` in `zone`.
  - `Reminders.displayTitle(String title, boolean locked) -> String`, which returns the exact locked text from Global Constraints when locked.

- [ ] **Step 1: Write failing tests**

```java
static final long H = 3_600_000L;
@Test public void farFutureGetsAllThree() { assertEquals(3, Reminders.slots(48*H, 0).size()); }
@Test public void dueIn30MinSchedulesOnlyDueAlarm() { List<long[]> s = Reminders.slots(H/2, 0); assertEquals(1, s.size()); assertEquals(2, s.get(0)[0]); assertEquals(H/2, s.get(0)[1]); }
@Test public void pastDueSchedulesNothing() { assertTrue(Reminders.slots(0, 5).isEmpty()); }
@Test public void requestCodesUniquePerSlot() { assertNotEquals(Reminders.requestCode(1,3), Reminders.requestCode(2,0)); assertEquals(23, Reminders.requestCode(2,3)); }
@Test public void nextOverdueIsNext9am() { ZoneId z = ZoneId.of("Asia/Kolkata");
  long at10 = ZonedDateTime.of(2026,12,12,10,0,0,0,z).toInstant().toEpochMilli();
  assertEquals(ZonedDateTime.of(2026,12,13,9,0,0,0,z).toInstant().toEpochMilli(), Reminders.nextOverdue(at10, z)); }
@Test public void lockedHidesTitle() { assertEquals("A task in a locked section is due", Reminders.displayTitle("Secret", true)); assertEquals("Secret", Reminders.displayTitle("Secret", false)); }
```

- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Commit `feat: reminder timing logic`.

### Task 5: Database

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/Db.java`, `Section.java`, `Task.java` (plain classes with public fields matching the spec columns)

**Interfaces:**
- Produces (all on `Db`, from `Db.get(Context)` singleton):
  - Sections: `listSections() -> List<Section>` ordered by `position`; `addSection(String name) -> long`; `renameSection(long id, String name)`; `setSectionLock(long id, String hashOrNull, String saltOrNull)`; `moveSection(long id, int delta)`; `deleteSection(long id)`, which deletes its tasks too; `openTaskCount(long sectionId) -> int`.
  - Tasks: `listTasks(long sectionId) -> List<Task>`, excluding deleted, open first by `due_at` with NULLs last, then done; `getTask(long id) -> Task`; `allPendingTasks() -> List<Task>`, meaning not done, not deleted, with a due date; `unratedTasks() -> List<Task>`; `addTask(Task t) -> long`; `updateTask(Task t)`; `setDone(long id, boolean done)`, which sets `done_at` and `xp_awarded`; `deleteTask(long id)`, a soft delete if done and a hard delete otherwise.
  - XP: `totalXp() -> int`, which is `SUM(xp) WHERE xp_awarded=1` and includes soft-deleted rows.
  - `Task` also has `boolean unrated`, stored as column `unrated 0/1`.

- [ ] **Step 1:** Implement schema version 1 as in the spec, plus `deleted` and `unrated` columns on `task`. Foreign key with cascade, or manual delete in `deleteSection`.
- [ ] **Step 2:** Run `.\gradlew.bat assembleDebug`. Expected: BUILD SUCCESSFUL. There's no JVM test because SQLite needs a device. Task 9's on-device checklist covers soft-delete XP and unticking.
- [ ] **Step 3:** Commit `feat: SQLite storage`.

### Task 6: Screens, XP bar, settings

**Files:**
- Create: `MainActivity.java` (replace the stub), `SectionActivity.java`, `TaskEditActivity.java`, `SettingsActivity.java`, layouts `res/layout/*.xml`, `res/values/styles.xml`, launcher icon `res/mipmap-*/icon` (builder's design)
- Modify: manifest, registering the activities

**Interfaces:**
- Consumes: `Db` (Task 5), `Xp` (Task 1), `Gemini` (Task 2).
- Produces: intent extras `"section_id"` (long) for `SectionActivity`, and `"task_id"` (long, absent = new) plus `"section_id"` for `TaskEditActivity`. `MainActivity.refreshXpBar()` is called in `onResume`.

- [ ] **Step 1:** Home screen. XP bar (`ProgressBar` horizontal plus text "Lv {level} · {into}/{needed} XP"), section list (`ListView`), "+" button that opens a name dialog (trimmed name must not be empty), and a settings icon. Long-press menu: Rename, Move up, Move down, Delete (confirm dialog). Lock items come in Task 7.
- [ ] **Step 2:** Section screen. Tasks as in the spec: checkbox, title, due date (red if past), "+{xp} XP" badge, and "?" if unrated. Checking a box calls `Db.setDone`. The section screen has its own XP bar, the same view as Home's, and animates it to the new value with `ObjectAnimator` on `progress` (~400 ms). If the level went up, show a "Level up!" toast. Tap a row to edit; long-press to delete with confirm.
- [ ] **Step 3:** Task editor. Title (trimmed, required), notes, optional due date (`DatePickerDialog`, then `TimePickerDialog` preset to 18:00, with a clear button), and a difficulty `Spinner` 1–5 showing XP. For a new task with no manual pick, save immediately as difficulty 2 + unrated, then rate it on a background thread and update the row if the result isn't -1. A manual pick clears `unrated`.
- [ ] **Step 4:** Settings. Gemini key (password-type `EditText`) and model (default `Gemini.DEFAULT_MODEL`), saved to the `settings` prefs. Permission rows come in Task 8.
- [ ] **Step 5:** In `MainActivity.onResume`, if there's network and a key, re-rate `Db.unratedTasks()` on a background thread.
- [ ] **Step 6:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 7:** Commit `feat: sections, tasks, XP bar, settings`.

### Task 7: Section locks

**Files:**
- Create: `App.java` (an `Application` subclass, registered in the manifest)
- Modify: `MainActivity.java` (long-press: Lock / Change password / Remove lock), `SectionActivity.java` (refuses to open if locked and not unlocked)

**Interfaces:**
- Consumes: `Lock` (Task 3), `Db.setSectionLock`.
- Produces: `App.isUnlocked(long sectionId) -> boolean` and `App.markUnlocked(long sectionId)`. The unlocked set is cleared when the started-activity count reaches 0 (`ActivityLifecycleCallbacks`).

- [ ] **Step 1:** Lock dialog: password plus confirm. Both must be non-empty and match. Change and Remove ask for the current password first and use `Lock.verify`. Tapping a locked section asks for the password; a wrong one shows a toast and doesn't open it. Delete of a locked section works without a password but shows a warning that its tasks are wiped.
- [ ] **Step 2:** Home list shows a lock icon and no task count for locked sections.
- [ ] **Step 3:** Run `.\gradlew.bat assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4:** Commit `feat: password-locked sections`.

### Task 8: Notifications and alarms

**Files:**
- Create: `ReminderReceiver.java`, `AlarmService.java` (foreground service, type `mediaPlayback` or `specialUse`; builder checks which type targetSdk 37 accepts for alarm ringing), `AlarmActivity.java`, `BootReceiver.java`
- Modify: `Reminders.java` (add Android scheduling), manifest, `SettingsActivity.java`, `MainActivity.java`, and every Db write site in `SectionActivity`/`TaskEditActivity`

**Interfaces:**
- Consumes: `Reminders.slots/requestCode/nextOverdue/displayTitle` (Task 4), `Db.allPendingTasks/getTask/setDone`. The title shown depends only on whether the section has a lock (`pw_hash != null`), not on `App.isUnlocked`.
- Produces: `Reminders.schedule(Context, Task, boolean sectionLocked)`, which cancels slots 0–3 and then sets the future ones (slot 3 only if overdue and not done). `Reminders.cancel(Context, long taskId)`. `Reminders.rescheduleAll(Context)`. Intent extras for `ReminderReceiver`: `"task_id"`, `"slot"`.

- [ ] **Step 1:** Manifest: `POST_NOTIFICATIONS`, `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE` (+ the matching type permission), `WAKE_LOCK`. `AlarmActivity` gets `showWhenLocked` and `turnScreenOn`. Register `BootReceiver` for `BOOT_COMPLETED`.
- [ ] **Step 2:** Two notification channels: `reminders` (default importance) and `alarms` (high importance, alarm sound with `USAGE_ALARM`).
- [ ] **Step 3:** Scheduling. Slots 1–2 use `AlarmManager.setAlarmClock`; slots 0 and 3 use `setExactAndAllowWhileIdle`. Call `Reminders.schedule` after every task add/edit/tick, `Reminders.cancel` on delete, cancel all of a section's tasks before `deleteSection`, and `rescheduleAll` on app start, on boot, and after lock/unlock changes, since the title text depends on the lock.
- [ ] **Step 4:** `ReminderReceiver`. It reloads the task and exits if it's missing, done or deleted (stale alarm). For slots 0/3, it posts a notification with `displayTitle`. For slot 3, it also schedules the next day's overdue notification. For slots 1/2, it starts `AlarmService`. When slot 2 fires and the task isn't done, it schedules slot 3.
- [ ] **Step 5:** `AlarmService` plays `RingtoneManager.getDefaultUri(TYPE_ALARM)`, looping, with `USAGE_ALARM`. It posts an ongoing notification on `alarms` with a full-screen intent to `AlarmActivity`, and stops itself after 2 min. `AlarmActivity` shows `displayTitle`; its Dismiss, Snooze 10 min (one `setAlarmClock` with slot 2's request code) and Mark done buttons all stop the service. Mark done calls `Db.setDone` and `Reminders.cancel`.
- [ ] **Step 6:** Permissions. On first launch, request `POST_NOTIFICATIONS`. In Settings, add rows for notifications, exact alarms (`AlarmManager.canScheduleExactAlarms`) and full-screen intents (`NotificationManager.canUseFullScreenIntent`). Each shows OK or red, and tapping a red row opens the matching system settings screen. Home shows a red banner linking to Settings while any of them is missing.
- [ ] **Step 7:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, all unit tests pass.
- [ ] **Step 8:** Commit `feat: due-date notifications and alarms`.

### Task 9: APK + on-device check

**Files:**
- Create: `todo/QuestList.apk` (copied from `app/build/outputs/apk/debug/app-debug.apk`, the same convention as `converter/Carbon.apk`)

- [ ] **Step 1:** Run `.\gradlew.bat assembleDebug` and copy the APK.
- [ ] **Step 2:** Hand the APK to the owner with this checklist:
  1. Add section "Test". Add task "Write essay" with a key set: XP fills in within ~8 s. With airplane mode on: the task saves as "?" at 40 XP, and the rating updates when you go back online.
  2. Tick it: the bar fills. Untick it: XP goes back. Tick it again, then delete it: XP stays.
  3. Lock "Test": the home list shows the lock and no count. Leave the app and come back: it asks for the password. A wrong password doesn't open it.
  4. Task due in 5 min: the alarm rings at due with the phone locked, full screen. Snooze rings again in 10 min. Mark done stops it.
  5. Task due in 3 min, then mark it done before then: nothing rings.
  6. Task in a locked section due in 2 min: the alarm says "A task in a locked section is due".
  7. Task due in 70 min, then restart the phone: the 1 h alarm still rings.
- [ ] **Step 3:** Commit `chore: build Quest List APK`.
