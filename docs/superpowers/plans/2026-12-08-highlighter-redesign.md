# Highlighter Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Restyle Quest List in the light/dark "Highlighter" look, and add three features:
- AI or manual task priority
- late-task pinning
- per-section sorting
- rank titles on a flat 150 XP/level curve

**Architecture:** The pure logic is JVM-tested and lives in `Xp` (curve and ranks), `Gemini.parseRating` and the new `TaskOrder`. The look comes from:
- custom theme attributes, with two themes (light and dark)
- shape and layer-list drawables that reference those attributes
- a `BaseActivity` that applies the saved theme and recreates when it changes

Every screen keeps its current structure and is restyled in place. The data layer gains one `priority` column (DB v2).

**Tech Stack:** Java, Android Gradle Plugin 9.4.0, plain Views/XML, minSdk 29, targetSdk 37. JUnit 4 and org.json are test-only.

**Spec:** `docs/superpowers/specs/2026-12-08-highlighter-redesign-design.md` (binding). The v1 spec it builds on is `docs/superpowers/specs/2026-12-08-todo-xp-design.md`.

## Global Constraints

**Project**
- Project `C:\Users\runsc\PrintApp\todo`, package `com.printapp.questlist`.
- Build and test with `.\gradlew.bat testDebugUnitTest assembleDebug`.
- No runtime third-party libraries, no AndroidX, no Compose or Kotlin. Plain Views and XML.

**Colours**

| Role | Light | Dark |
|---|---|---|
| bg | `#FFFFFF` | `#121212` |
| ink | `#111111` | `#F2F2F2` |
| muted | `#444444` | `#CFCFCF` |
| yellow | `#FFE14D` | `#FFE14D` |
| header highlight | `#FFE14D` | `#8A6D00` |
| late stroke/shadow | `#E5484D` | `#FF6B6F` |
| late text | `#C8262B` | `#FF8A8D` |

- Priority dots: high `#E5484D`, mid `#F5B800`, low `#30A46C`.

**Text and theme**
- Text is never under 11sp. Body text is 14–16sp and meta text 12sp. Titles use `sans-serif-black` or bold.
- Theme choice lives in SharedPreferences `settings`, key `dark` (boolean, default false). The ☾/☀ toggle calls `recreate()`, never finish plus start, so `App` keeps unlocked sections unlocked.

**Priority, XP and ranks**
- Priority values: 1 = low, 2 = mid, 3 = high. The DB column is `priority INTEGER NOT NULL DEFAULT 2`, schema version 2.
- XP: a task is worth difficulty × 20. Every level costs 150 XP.
- Ranks: Rookie Lv 1–20, Tasker 21–40, Achiever 41–70, Task Master 71–100, Legend 101+.

**Sorting and late tasks**
- Sort pref key is `sort_<sectionId>`. Values: `priority` (the default), `due`, `newest`, `oldest`, `xp`.
- The late tag text is exactly `NOT COMPLETED`.

**Must not break:** alarms, snooze, Mark done (including the live refresh through `App.dataChanged`), locks, `FLAG_SECURE` on locked screens, or the Recents gate.

## Review Focus

1. **DB upgrade from v1 with existing tasks:** every task keeps its XP and done state, and gets priority 2. Verified on device by installing over the current APK; the Task 2 build step includes the `onUpgrade` code.
2. **Gemini replies `"4"` only, or `"4, high"`:** difficulty 4, priority 2. Test: `GeminiTest.difficultyOnlyDefaultsMidPriority`.
3. **Sorting while two late tasks and no-due-date tasks exist in `due` mode:** late tasks come first, oldest due first, and tasks with no due date come last. Test: `TaskOrderTest.dueModeLateFirstNoDueLast`.
4. **Theme toggle inside an unlocked locked-section:** the section stays open after `recreate()`. Manual check in Task 4. Covered by the `isChangingConfigurations` rule above.
5. **Exactly hitting a rank boundary (Lv 21) when ticking a task:** the "New rank: Tasker!" dialog shows once, and unticking back below the boundary shows nothing. Test: `XpTest.rankBoundaries`. The dialog trigger is in Task 5.

---

### Task 1: Flat XP curve and ranks

**Files:**
- Modify: `app/src/main/java/com/printapp/questlist/Xp.java`
- Test: rewrite `app/src/test/java/com/printapp/questlist/XpTest.java`

**Interfaces:**
- Produces:
  - `Xp.PER_LEVEL = 150`
  - `Xp.levelOf(int total) -> Xp.Level{level, into, needed}`, unchanged shape
  - `Xp.rankOf(int level) -> String`
  - `Xp.nextRankLevel(int level) -> int`, which returns -1 at Legend
  - `Xp.forDifficulty` is unchanged.

- [ ] **Step 1: Rewrite XpTest**

```java
@Test public void xpPerDifficulty() { assertEquals(20, Xp.forDifficulty(1)); assertEquals(100, Xp.forDifficulty(5)); }
@Test public void zeroIsLevel1() { Xp.Level l = Xp.levelOf(0); assertEquals(1, l.level); assertEquals(0, l.into); assertEquals(150, l.needed); }
@Test public void justBelowBoundary() { Xp.Level l = Xp.levelOf(149); assertEquals(1, l.level); assertEquals(149, l.into); }
@Test public void exactBoundary() { Xp.Level l = Xp.levelOf(150); assertEquals(2, l.level); assertEquals(0, l.into); assertEquals(150, l.needed); }
@Test public void level21At3000() { assertEquals(21, Xp.levelOf(3000).level); }
@Test public void rankBoundaries() {
  assertEquals("Rookie", Xp.rankOf(1)); assertEquals("Rookie", Xp.rankOf(20)); assertEquals("Tasker", Xp.rankOf(21));
  assertEquals("Tasker", Xp.rankOf(40)); assertEquals("Achiever", Xp.rankOf(41)); assertEquals("Achiever", Xp.rankOf(70));
  assertEquals("Task Master", Xp.rankOf(71)); assertEquals("Task Master", Xp.rankOf(100)); assertEquals("Legend", Xp.rankOf(101)); }
@Test public void nextRank() { assertEquals(21, Xp.nextRankLevel(1)); assertEquals(41, Xp.nextRankLevel(21)); assertEquals(71, Xp.nextRankLevel(70));
  assertEquals(101, Xp.nextRankLevel(71)); assertEquals(-1, Xp.nextRankLevel(101)); }
```

- [ ] **Step 2:** Run `.\gradlew.bat testDebugUnitTest`. Expected: FAIL. The new methods are missing, and the old curve gives the wrong levels.
- [ ] **Step 3:** Implement. `levelOf` is `new Level(1 + total/150, total % 150, 150)`. Treat negative totals as 0. The rank thresholds come from Global Constraints.
- [ ] **Step 4:** Run it. Expected: all pass, with XpTest at 7.
- [ ] **Step 5:** Commit with message `feat: flat 150 XP levels and rank titles`.

### Task 2: Priority data and Gemini rating

**Files:**
- Modify: `Task.java` (add `public int priority = 2;`).
- Modify: `Db.java`:
  - version 2
  - `onCreate` gets the new column
  - `onUpgrade`: `if (o < 2) ALTER TABLE task ADD COLUMN priority INTEGER NOT NULL DEFAULT 2`
  - `TASK_COLS`, `task(Cursor)` and `values(Task)` include priority
  - new method `lateTaskCount(long sectionId, long now) -> int`, which counts tasks that are open, not deleted, and have `due_at < now`
- Modify: `Gemini.java`.
- Modify: `Rating.java`.
- Modify: `GeminiTest.java`.

**Interfaces:**
- Produces:
  - `Task.priority`
  - `Db.lateTaskCount(long, long)`
  - `Gemini.parseRating(String json) -> int[]` (`{difficulty, priority}` or `null`). This replaces `parseDifficulty`.
  - `Gemini.rate(String key, String model, String title, String notes, Long dueAt, long now) -> int[]` (or `null`).
- Consumes: nothing new.

- [ ] **Step 1: Update GeminiTest.** Keep the `wrap(text)` helper. Replace the six old tests with these:

```java
@Test public void bothDigits() { assertArrayEquals(new int[]{3, 2}, Gemini.parseRating(wrap("3 2"))); }
@Test public void chatter() { assertArrayEquals(new int[]{4, 3}, Gemini.parseRating(wrap("Difficulty: 4, priority: 3"))); }
@Test public void difficultyOnlyDefaultsMidPriority() { assertArrayEquals(new int[]{4, 2}, Gemini.parseRating(wrap("4"))); }
@Test public void badPriorityDigitDefaultsMid() { assertArrayEquals(new int[]{5, 2}, Gemini.parseRating(wrap("5 9"))); }
@Test public void outOfRangeDifficultyFails() { assertNull(Gemini.parseRating(wrap("7 2"))); }
@Test public void emptyFails() { assertNull(Gemini.parseRating(wrap(""))); }
@Test public void notJsonFails() { assertNull(Gemini.parseRating("<html>quota</html>")); }
@Test public void noCandidatesFails() { assertNull(Gemini.parseRating("{}")); }
```

- [ ] **Step 2:** Run the tests. Expected: compile FAIL, because there is no `parseRating`.
- [ ] **Step 3: Implement `parseRating`.**
  - The first digit in the reply must be 1–5 and becomes the difficulty. Otherwise return null.
  - The next digit after it becomes the priority if it is 1–3. Otherwise priority is 2.
  - Any exception returns null.
- [ ] **Step 4: Update the prompt in `rate`.** Use exactly this text:

  > Rate this to-do task. First digit: difficulty 1 (trivial, minutes) to 5 (major, days of effort). Second digit: priority 1 (low) to 3 (high), considering how soon it is due. Reply with two digits separated by a space, nothing else.

  Then add three lines: `Task: {title}`, `Notes: {notes}`, and `Due: {due}`.
  - `{due}` is "no due date", "overdue", "in N hours" if under 48 h, or "in N days".
  - Keep the timeouts, the header key and `thinkingBudget 0`.
- [ ] **Step 5: Update `Rating.rateAsync`.** Call the new `rate` with `fresh.dueAt` and `System.currentTimeMillis()`. On a non-null result where the task is still unrated, set both `difficulty` and `priority`.
- [ ] **Step 6: Bump the DB to version 2.** Make the `onCreate` and `onUpgrade` changes from the Files list.
- [ ] **Step 7:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL. GeminiTest has 8 tests and all suites are green.
- [ ] **Step 8:** Commit with message `feat: task priority column and AI priority rating`.

### Task 3: Task ordering

**Files:**
- Create: `app/src/main/java/com/printapp/questlist/TaskOrder.java`
- Test: `app/src/test/java/com/printapp/questlist/TaskOrderTest.java`

**Interfaces:**
- Consumes: `Task` (id, priority, dueAt, createdAt, xp, doneAt).
- Produces:
  - `TaskOrder.MODES = {"priority","due","newest","oldest","xp"}`
  - `TaskOrder.LABELS = {"Priority (high first)","Due date (soonest)","Newest first","Oldest first","Most XP"}`
  - `TaskOrder.isLate(Task t, long now) -> boolean`, true when `doneAt == null && dueAt != null && dueAt < now`
  - `TaskOrder.arrange(List<Task> open, String mode, long now) -> List<Task>`, which returns a new list and never mutates its input
  - `TaskOrder.lateLabel(long dueAt, long now) -> String`
- Unknown modes behave like `priority`.

- [ ] **Step 1: Write the tests.** Use a helper `t(id, priority, dueAt, createdAt, xp)` that builds an open Task. Assume `now = 1_000_000_000L` and `H = 3_600_000L`.

```java
@Test public void lateFirstInEveryMode() { for (String m : TaskOrder.MODES) {
    List<Task> r = TaskOrder.arrange(list(t(1,3,now+H,5,20), t(2,1,now-H,1,20)), m, now); assertEquals(2, r.get(0).id); } }
@Test public void lateOldestDueFirst() { List<Task> r = TaskOrder.arrange(list(t(1,1,now-H,0,0), t(2,1,now-5*H,0,0)), "priority", now); assertEquals(2, r.get(0).id); }
@Test public void priorityModeHighFirstThenSoonestDue() { List<Task> r = TaskOrder.arrange(list(t(1,2,now+H,0,0), t(2,3,null,0,0), t(3,3,now+2*H,0,0)), "priority", now);
    assertEquals(3, r.get(0).id); assertEquals(2, r.get(1).id); assertEquals(1, r.get(2).id); }
@Test public void dueModeLateFirstNoDueLast() { List<Task> r = TaskOrder.arrange(list(t(1,1,null,0,0), t(2,1,now+2*H,0,0), t(3,1,now-H,0,0), t(4,3,now+H,0,0)), "due", now);
    assertEquals(3, r.get(0).id); assertEquals(4, r.get(1).id); assertEquals(2, r.get(2).id); assertEquals(1, r.get(3).id); }
@Test public void newestAndOldest() { List<Task> in = list(t(1,1,null,10,0), t(2,1,null,30,0));
    assertEquals(2, TaskOrder.arrange(in, "newest", now).get(0).id); assertEquals(1, TaskOrder.arrange(in, "oldest", now).get(0).id); }
@Test public void mostXp() { assertEquals(2, TaskOrder.arrange(list(t(1,1,null,0,20), t(2,1,null,0,80)), "xp", now).get(0).id); }
@Test public void inputNotMutated() { List<Task> in = list(t(1,1,null,0,0), t(2,3,null,0,0)); TaskOrder.arrange(in, "priority", now); assertEquals(1, in.get(0).id); }
@Test public void lateLabels() { assertEquals("1 h late", TaskOrder.lateLabel(now - H/2, now)); assertEquals("5 h late", TaskOrder.lateLabel(now - 5*H, now));
    assertEquals("1 day late", TaskOrder.lateLabel(now - 26*H, now)); assertEquals("2 days late", TaskOrder.lateLabel(now - 49*H, now)); }
```

- [ ] **Step 2:** Run the tests. Expected: compile FAIL.
- [ ] **Step 3: Implement `TaskOrder`.** Use one `Comparator` per mode, with the tie-breaks from the spec, and put the late tasks in front.
  - `lateLabel` gives whole hours under 24 h, with a minimum of 1. From 24 h it gives whole days: "1 day" singular, otherwise "N days".
- [ ] **Step 4:** Run the tests. Expected: all pass.
- [ ] **Step 5:** Commit with message `feat: task ordering with late tasks pinned`.

### Task 4: Highlighter theme system and shared pieces

**Files:**
- Create:
  - `res/values/attrs.xml`, declaring these custom colour attributes: `qlBg`, `qlInk`, `qlMuted`, `qlYellow`, `qlHeaderHi`, `qlLateStroke`, `qlLateText`
  - `res/values/colors.xml`, holding the priority dot colours
- Modify: `res/values/app.xml`:
  - Replace the old theme with `Theme.QL.Light` (parent `@android:style/Theme.Material.Light.NoActionBar`) and `Theme.QL.Dark` (parent `@android:style/Theme.Material.NoActionBar`).
  - Both set the attributes, plus `android:windowBackground`, `android:colorBackground`, `android:textColorPrimary`, `android:textColorSecondary` and `android:colorAccent`, and `android:statusBarColor` matching bg, with light status-bar icons in the light theme.
- Create these drawables, all using `?attr/` colours:
  - `bg_card.xml`: layer-list, 4dp offset yellow shadow under a 12dp-radius bg fill with a 2.5dp ink stroke
  - `bg_card_late.xml`: the same, with the late stroke and late shadow
  - `bg_button_primary.xml`: yellow fill, ink stroke, 4dp ink shadow
  - `bg_chip.xml`: pill with an ink stroke
  - `bg_badge.xml`: ink fill with a 4dp radius
  - `bg_highlight.xml`: a header-highlight band covering the bottom ~55%
  - `progress_xp.xml`: ink-stroked track with a yellow clip fill
  - `dot.xml`: an oval, tinted per priority in code
- Create `java/.../BaseActivity.java`, and `java/.../Look.java`.
- Modify `AndroidManifest.xml`: the application theme becomes `@style/Theme.QL.Light`, and `.App` stays.
- Modify `res/layout/top_bar.xml`:
  - title with `bg_highlight`, 24sp black
  - ☾/☀ toggle button with id `bar_theme`
  - ⚙ settings button `bar_settings` and the `bar_add` "+" button, both keeping their ids
- Modify `res/layout/xp_bar.xml`. It keeps `xp_text` and `xp_progress`, and adds:
  - `xp_level`: a "LV n" badge
  - `xp_rank`: the rank name, black weight
- Modify `XpBar.java`:
  - fills `xp_level` and `xp_rank`
  - `xp_text` shows `"{into} / 150 XP · next rank at Lv {N}"`, or `"{into} / 150 XP"` at Legend
  - the progress uses `progress_xp`
- Every activity (Main, Section, TaskEdit, Settings, Alarm) changes `extends Activity` to `extends BaseActivity`.

**Interfaces:**
- Produces:
  - `Look.isDark(Context) -> boolean`
  - `Look.apply(Activity)`, which calls `setTheme`
  - `Look.toggle(Activity)`, which flips the pref and calls `recreate()`
  - `Look.color(Context, int attr) -> int`
  - `Look.priorityColor(Context, int priority) -> int`
  - `BaseActivity`:
    - `onCreate` calls `Look.apply` before `super.onCreate`
    - `onResume` calls `recreate()` when `Look.isDark` differs from the value it was created with
    - wires `bar_theme`, if present, to `Look.toggle` and sets its text to ☾ (light) or ☀ (dark)
- Consumes: `Xp.rankOf`, `Xp.nextRankLevel` (Task 1).

- [ ] **Step 1:** Create the attrs, colours, themes and drawables. Values come from Global Constraints.
- [ ] **Step 2:** Create `Look` and `BaseActivity`. Switch every activity to `BaseActivity`, keeping the order: theme, then `super.onCreate`, then the activity's own onCreate body.
  - The existing `FLAG_SECURE` code must stay before `setContentView`.
- [ ] **Step 3:** Restyle `top_bar.xml` and `xp_bar.xml`, and update `XpBar.bind`. Keep its signature.
- [ ] **Step 4:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, all tests green.
- [ ] **Step 5:** Commit with message `feat: Highlighter light/dark theme system`.

### Task 5: Section screen restyle, priority, late pinning, sort, rank-up

**Files:**
- Modify: `res/layout/row_task.xml` and `res/layout/activity_list.xml`. The list gets no dividers and 14dp side padding, and the cards are spaced 12dp apart.
- Create: `res/layout/popup_sort.xml`.
- Modify: `SectionActivity.java`.

**Interfaces:**
- Consumes:
  - `TaskOrder.arrange/isLate/lateLabel/MODES/LABELS` (Task 3)
  - `Task.priority` (Task 2)
  - `Look.color/priorityColor` and the drawables (Task 4)
  - `Xp.rankOf` (Task 1)
- Produces: the sort pref `sort_<sectionId>`.

- [ ] **Step 1: Cards.** `row_task.xml` becomes a card with `bg_card`, holding:
  - an ink-outlined checkbox
  - the priority dot
  - the title, 16sp bold
  - a meta line, 12sp: the due date and "+N XP", or "?" when unrated
  - a `late_tag` TextView reading `NOT COMPLETED`: 11sp black weight, a late-stroke pill and bg-coloured text, hidden unless the task is late

  Late cards use `bg_card_late`, and their meta line reads `"{lateLabel} · {date}"` in the late-text colour. Done cards keep strikethrough and get muted text.
- [ ] **Step 2: Order.** `refresh()` splits `Db.listTasks` into open and done tasks. It calls `TaskOrder.arrange(open, mode, now)`, then the done header and the done tasks as now.

  The done header row becomes a 12sp black-weight muted text row: `DONE (N) ▸/▾`.
- [ ] **Step 3: Sort chip.** Put a sort chip (`bg_chip`) below the header showing the current label with "▾". Tapping it opens a popup (`popup_sort.xml`, a `bg_card` panel) that:
  - lists `TaskOrder.LABELS`, with ✓ on the current one
  - ends with the footer "Late tasks always stay on top."

  Picking a label saves `sort_<sectionId>`, then refreshes.
- [ ] **Step 4: Header.** The header shows the section title in `top_bar` and the XP bar with the LV badge, rank and bar.
- [ ] **Step 5: Rank-up.** In `syncXp`, if `Xp.rankOf(after.level)` differs from `rankOf(before.level)` and `after > before`, show an AlertDialog titled `New rank: {rank}!` with an OK button. Otherwise keep the "Level up!" toast for a plain level-up. Keep the reset-to-0 before animating on level-up.
- [ ] **Step 6:** Keep every existing behaviour:
  - the checkbox recycling guard
  - `afterTaskChanged`
  - the `App.setOnDataChanged` registration in onResume/onPause
  - the lock gate in `onStart`
  - `FLAG_SECURE`
  - long-press delete
- [ ] **Step 7:** Build with `.\gradlew.bat testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 8:** Commit with message `feat: Highlighter section screen with priority, late pinning and sort`.

### Task 6: Home screen restyle

**Files:**
- Modify: `res/layout/activity_list.xml`. This layout is shared with SectionActivity, so either add the home-only views as hidden or create `activity_home.xml`. Builder's call: create `activity_home.xml`.
- Modify: `res/layout/row_section.xml`.
- Modify: `MainActivity.java`.

**Interfaces:**
- Consumes:
  - `Db.lateTaskCount` (Task 2)
  - `XpBar.bind` and `xp_bar.xml` (Task 4)
  - `Look` (Task 4)

- [ ] **Step 1: Layout.** `activity_home.xml` contains, in order:
  - the top bar, titled "Quest List", with the toggle and ⚙. There's no "+" there; hide `bar_add`.
  - a "YOUR RANK" card (`bg_card`) that holds the `xp_bar` include, with the rank in 24sp black on `bg_highlight`
  - a red-outlined banner, keeping the `banner` id and its behaviour
  - a "SECTIONS" label, 13sp black
  - the ListView of section rows
  - a "+ NEW SECTION" button (`bg_button_primary`, black weight) that opens the existing add-section dialog
- [ ] **Step 2: Section rows.** `row_section.xml` becomes a `bg_card` row with the name (16sp black) and a count on the right:
  - `"{N late} · {M open}"`, with N late in the late-text colour and omitted when 0
  - for locked sections: `🔒 name` and the word `locked`, with no counts
- [ ] **Step 3:** Keep every existing behaviour:
  - long-press menu, locks, `afterLockChanged`
  - the permission banner, the `POST_NOTIFICATIONS` request
  - `App.setOnDataChanged`
  - rating unrated tasks on resume
- [ ] **Step 4:** Build. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5:** Commit with message `feat: Highlighter home with rank card`.

### Task 7: Task editor priority, plus Settings and Alarm restyle

**Files:**
- Modify: `res/layout/activity_task_edit.xml`, `TaskEditActivity.java`.
- Modify: `res/layout/activity_settings.xml`, `SettingsActivity.java`.
- Modify: `AlarmActivity.java`.

**Interfaces:**
- Consumes: `Task.priority`, `Look`, and the drawables.

- [ ] **Step 1: Editor.** The inputs get ink-outlined backgrounds (`bg_chip`-style, with a 12dp radius). Add a "Priority" row with three tappable dots: Low (green), Mid (yellow) and High (red). The selected dot has an ink ring.

  The existing difficulty spinner keeps its "Auto (rate with AI)" entry, which is the single Auto switch:
  - picking a difficulty or a priority by hand sets `unrated = false`
  - when Auto is chosen for a new task, it saves difficulty 2 and priority 2 with `unrated = true`, then rates
  - an existing rated task left on Auto keeps its values

  Save and restore the picked priority in `onSaveInstanceState`, like `dueAt`. The save button uses `bg_button_primary`. Keep every existing save rule, including:
  - re-reading the task
  - prevDue
  - `Reminders.cancel` when the due date changes
  - the lock gate
  - `FLAG_SECURE`
- [ ] **Step 2: Settings.** Restyle the rows as `bg_card` rows. OK shows as ink text and Fix as late-text bold. The key and model fields are outlined.
- [ ] **Step 3: Alarm screen.**
  - It uses the theme background, with the title at 32sp black weight (still via `displayTitle`), the priority dot and the due line.
  - The three buttons are chunky outlined buttons (`bg_chip` style, 12dp radius, 52dp tall). Mark done uses `bg_button_primary`.
  - All of `handle()` stays as is.
- [ ] **Step 4:** Build. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5:** Commit with message `feat: Highlighter editor with priority, settings and alarm screens`.

### Task 8: APK

- [ ] **Step 1:** Run `.\gradlew.bat testDebugUnitTest assembleDebug`, then copy `app/build/outputs/apk/debug/app-debug.apk` to `QuestList.apk`.
- [ ] **Step 2:** Commit with message `chore: rebuild Quest List APK`.
- [ ] **Step 3:** Owner checklist:
  1. Install over the old app. Your tasks and XP are still there, and the level is recalculated.
  2. Toggle ☾/☀ on every screen. Inside an unlocked locked section, it stays open.
  3. Add a task with a key: within a few seconds it gets a priority dot and XP. A task due tomorrow should tend to come out high.
  4. Make a task already late. It sits on top with a red border and NOT COMPLETED in every sort mode.
  5. Change the sort, leave, and come back. The choice is remembered for that section only.
  6. Reach a new rank, for example by ticking enough tasks on a fresh install. The "New rank" dialog appears.
  7. Alarms, snooze, Mark done and locks still behave as before.
