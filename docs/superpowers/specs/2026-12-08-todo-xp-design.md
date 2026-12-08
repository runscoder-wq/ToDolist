# Quest List: to-do app with XP, locks and alarms (design)

Date: 2026-12-08. Status: awaiting owner approval. Native Java confirmed; no web UI libraries
(Kokonut UI / shadcn ruled out, as they are React-only).

## Intent

A personal Android to-do app for the owner's own phone. It makes finishing
tasks feel rewarding: each task is worth XP based on how hard it is, and XP
fills a level bar. Tasks live in sections the owner creates. Private sections
can be password-locked. Due dates trigger notifications and real alarm-style
ringing so deadlines don't slip.

## Goals

- Installable APK, native Android (not a web view).
- User-created sections; tasks inside each section.
- XP per task from Gemini (free API) judging difficulty; total XP -> level + bar.
- Per-section password lock, password stored only on the phone.
- Due date + time per task; notifications before the deadline; loud alarm
  1 hour before and at the deadline if the task is not done.
- Works offline except the Gemini call.

## Non-goals

- Other users, accounts, cloud sync, backup, Play Store release.
- Recurring tasks, subtasks, tags, search, widgets, themes.
- Leaderboards, achievements, streaks.

## Anti-goals (failure even if it "works")

- An alarm that silently doesn't fire (after reboot, in Doze, or because a
  permission was never granted without telling the user).
- A locked section's task titles showing up anywhere unlocked: list, notification,
  lock screen, alarm screen.
- Being unable to add a task because Gemini is down, slow, or out of quota.
- XP that can be farmed by ticking/unticking the same task.

## Constraints

- Reuse the toolchain in `C:\Users\runsc\PrintApp\converter`: Gradle Kotlin DSL,
  Java, `compileSdk`/`targetSdk` 37, `minSdk` 29. New project at
  `C:\Users\runsc\PrintApp\todo`, package `com.printapp.questlist`.
- No third-party libraries: SQLite via `SQLiteOpenHelper`, HTTP via
  `HttpURLConnection`, JSON via `org.json`. Plain Views/XML layouts.
- Sideloaded APK, so Play policy limits on `USE_EXACT_ALARM` /
  full-screen intents do not apply.

## Approaches considered

1. **Native Java (chosen by owner).** Standard Android screens, local SQLite,
   AlarmManager. Most native feel; alarms and lock-screen behaviour need
   no workarounds. More UI code.
2. HTML/JS screens in a WebView APK with a Java bridge for alarms. Less UI
   code, but it's a web page in an app, which the owner explicitly rejected.
3. Flutter / React Native. A new toolchain to install for no gain. Dropped.

## Design

### Data (SQLite)

- `section(id, name, position, pw_hash NULL, pw_salt NULL)`. A section is
  locked when `pw_hash` is set.
- `task(id, section_id, title, notes, difficulty 1-5, xp, due_at NULL (epoch ms),
  done_at NULL, xp_awarded 0/1, created_at)`.
- Total XP = `SUM(xp) WHERE xp_awarded=1`, computed live, not stored.

### XP and levels

- When a task is added, the app asks Gemini to rate its difficulty 1-5
  (prompt: title + notes, reply must be a single digit). XP = difficulty x 20
  (20/40/60/80/100). The rating shows on the task and can be overridden by
  tapping it.
- Fallback: if there's no key, no network, a timeout (~8 s), or the reply
  isn't a digit, the task is saved at difficulty 2 and marked "unrated".
  Unrated tasks are retried the next time the app opens online. The user can
  always pick the rating by hand.
- Completing a task awards its XP once. Unticking a task removes its XP.
  Re-ticking awards it again. Total XP is always the sum of tasks currently
  done, so ticking and unticking can't farm XP.
  Deleting a done task keeps its XP. It's a soft delete: the row gets
  `deleted=1` and is hidden, so you can clean up old tasks without losing
  progress. Deleting an open task removes its row. (Claude's call; add
  `deleted 0/1` to `task`.)
- Level curve: reaching level n+1 costs 100 x n XP from level n
  (L1->L2: 100, L2->L3: 200, ...). The top bar shows level, XP into the level,
  and XP needed for the next one. Completing a task plays a short bar-fill
  animation, plus a "Level up!" toast when you level up.
- Gemini key and model name go in Settings (stored in SharedPreferences).
  Default model: the current free-tier Flash model (builder verifies the
  name at build time). Endpoint:
  `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`.

### Screens

1. **Home:** XP bar at top, list of sections (name, lock icon if locked, count
   of open tasks; locked sections show no count). "+" adds a section.
   Long-press a section to rename, lock/unlock/change password, delete, or
   move up/down.
2. **Section:** open tasks sorted by due date (no due date last), then a
   collapsed "Done" group. Each row: checkbox, title, due date (red if overdue),
   XP badge. "+" adds a task.
3. **Task editor:** title, notes, due date picker + time picker (time defaults
   to 18:00), difficulty/XP (auto-filled, editable).
4. **Settings:** Gemini key, model name, permission status with buttons that
   open the right system screens (notifications, alarms & reminders, full-screen
   alerts).
5. **Alarm screen:** full-screen, shown over the lock screen. Shows the task
   title (or "A locked task" for locked sections). Buttons: Dismiss, Snooze
   10 min, Mark done.

### Lock

- Password is hashed with PBKDF2-HMAC-SHA256 and a random salt. Only the hash
  is stored.
- Opening a locked section asks for the password. It stays unlocked until the
  app goes to the background.
- Removing or changing the lock requires the current password.
- Notifications and alarm screens for locked-section tasks never show the
  title. They say "A task in a locked section is due".
- Forgotten password: no recovery. "Delete section" works without the
  password and wipes its tasks. (Default; owner can change.)

### Reminders and alarms

For each task with a due date that isn't done, schedule:

- Notification 24 h before (skipped if already past).
- **Alarm** 1 h before: rings with the phone's default alarm sound and opens
  the full-screen alarm screen.
- **Alarm** at the due time.
- While overdue: one notification per day at 09:00, no more ringing.
  (Default; owner can change.)

Implementation notes:
- Use `AlarmManager.setAlarmClock()` for the ringing alarms (exact, survives
  Doze) and `setExactAndAllowWhileIdle()` for plain notifications. Declare
  `USE_EXACT_ALARM`.
- The alarm receiver posts a high-priority notification on an alarm channel
  with a full-screen intent, and starts a foreground service that plays the
  default alarm ringtone (`AudioAttributes.USAGE_ALARM`, looping) until it's
  dismissed or 2 minutes pass.
- `RECEIVE_BOOT_COMPLETED` receiver reschedules everything from the DB.
  Rescheduling also happens on any task create/edit/complete/delete, and on
  app start.
- Ask for `POST_NOTIFICATIONS` at first launch. If full-screen intents or
  exact alarms aren't granted, Settings shows a red warning, and so does the
  Home screen until they're fixed.
- Request codes for PendingIntents: `taskId * 10 + slot` (slot 0=24h, 1=1h,
  2=due, 3=overdue) so each one can be cancelled precisely.

## Left to the builder

- Layout styling, colours, icons, app icon.
- Exact Gemini prompt wording and model-name default.
- Snooze length (proposed 10 min), alarm auto-stop (proposed 2 min).
- One small self-check: a JVM unit test for the level math
  (XP -> level/progress) and the Gemini reply parser (digit / garbage / empty).
