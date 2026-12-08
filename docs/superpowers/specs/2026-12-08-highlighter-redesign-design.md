# Quest List redesign: Highlighter look, priority, ranks, sorting

Date: 2026-12-08. Builds on `2026-12-08-todo-xp-design.md` (the working v1 app on `master`).

## Intent

The app works. Now it should feel like its own thing and be more motivating to use:
- a bold, light, yellow look the owner picked from mockups ("Highlighter")
- a priority on every task
- late tasks that can't be missed
- per-section sorting
- rank titles that grow with level

## Goals

- **Highlighter style.** White background with black text. Chunky black-outlined rounded cards with an offset yellow "highlighter" shadow. Headers have a yellow highlighter swipe behind the title. Bold system font. Light is the default.
- **Light/dark switch.** A ☾/☀ button switches the whole app between light and dark, and the choice is remembered. Dark keeps the same layout on near-black, with white outlines and the same yellow.
- **Priority** on every task: high = red dot, mid = yellow dot, low = green dot. Gemini sets it in the same call that sets difficulty. The owner can set it by hand.
- **Task cards** in a section show:
  - a priority dot
  - the task name
  - the due date
  - the XP
- **Late tasks** are open tasks whose due date has passed. They get:
  - a red border and red shadow
  - a "NOT COMPLETED" tag
  - "N days late" or "N h late" text
  - a place above all other tasks, whatever the sort
- **Sort menu on every section.** The choice is remembered per section. Options:
  - Priority, high first (default)
  - Due date, soonest first
  - Newest first
  - Oldest first
  - Most XP
- **Ranks:**

  | Levels | Rank |
  |---|---|
  | 1–20 | Rookie |
  | 21–40 | Tasker |
  | 41–70 | Achiever |
  | 71–100 | Task Master |
  | 101+ | Legend |

  The rank shows on Home ("Your rank" card) and in every section header. Reaching a new rank shows a "New rank: X!" dialog.
- **New XP curve:** every level costs a flat 150 XP. A task stays worth difficulty × 20. Roughly: Tasker after about 60 tasks, Task Master after about 210, Legend after about 300.

## Non-goals

- No Jetpack Compose, AndroidX, Kotlin, custom fonts or other new libraries.
- No new animations beyond the existing XP bar fill.
- Priority does not change by itself as a deadline nears. Late handling covers urgency.
- No accounts. The rank lives on the phone with the XP.
- No board/column (kanban) view. On a phone it is one card list per section.

## Anti-goals

- Breaking alarms, snooze, Mark done, locks or the Recents protection that works now.
- Text under 11sp, or text below WCAG AA contrast in either theme. On white, use the darker red `#C8262B` for red text.
- Adding a task ever waiting on Gemini.
- Losing anyone's existing tasks or XP on upgrade.

## Constraints

- **Same project and toolchain:** `C:\Users\runsc\PrintApp\todo`, package `com.printapp.questlist`, minSdk 29, targetSdk 37. Plain Views and XML layouts. No runtime third-party libraries.
- **Database upgrade.** The database goes from version 1 to 2:
  - `ALTER TABLE task ADD COLUMN priority INTEGER NOT NULL DEFAULT 2`, where 1 = low, 2 = mid, 3 = high.
  - Existing tasks keep their XP and get mid priority. They are not re-rated.
- **Unit tests.** The 25 current JVM tests stay green, except the XpTest cases that encode the old curve. Rewrite those for the new curve.

## Approaches considered

1. **Restyle the existing Views (chosen by the owner).** Shape and layer-list drawables make the cards. Two colour sets cover light and dark. New features are added to the existing screens. No new dependencies, and the alarm and lock code stays untouched.
2. **Rewrite the UI in Jetpack Compose.** Easier rich animation, but it needs AndroidX and Kotlin and means rewriting every screen. That risks the working alarm and lock behaviour and makes the APK several MB bigger. Rejected.
3. **Custom-drawn Canvas views.** Far more work for no visible gain. Dropped.

## Design

### Look

**Colours:**

| Role | Light | Dark |
|---|---|---|
| Background | `#FFFFFF` | `#121212` |
| Ink (text, outlines) | `#111111` | `#F2F2F2` |
| Muted text | `#444444` | `#CFCFCF` |
| Highlighter yellow | `#FFE14D` | `#FFE14D` |
| Header highlight behind title | `#FFE14D` | `#8A6D00` |
| Late: border and shadow | `#E5484D` | `#FF6B6F` |
| Late: text | `#C8262B` | `#FF8A8D` |

- Priority dots: red `#E5484D`, yellow `#F5B800`, green `#30A46C`.

**Shapes:**
- **Cards:** a layer-list with a 4dp offset shadow rectangle under a 12dp-radius card with a 2.5dp ink stroke. The shadow is yellow normally and red when late.
- **Buttons:** primary buttons have a yellow fill, ink stroke and a 4dp ink shadow. Chips (the sort button and the Lv badge) are pills with an ink stroke.

**Type:** system `sans-serif`, bold or black weight for titles. Body text 14–16sp, meta text 12sp, never under 11sp.

**Theme switch:**
- `Theme.apply(Activity)` runs before `setContentView` in every activity and picks a light or dark theme from the SharedPreferences `settings` key `dark` (boolean, default false).
- The ☾/☀ button flips the key and calls `recreate()` on the current activity. The others pick it up when they are next created or resumed.
- Builder's call: use `onResume` plus a theme-check-and-recreate.
- `recreate()` is a configuration-change relaunch (`isChangingConfigurations()` is true), so `App` keeps unlocked sections unlocked across a theme switch. Keep it that way, and don't use finish plus startActivity.

### Screens (matching the approved mockups)

1. **Home**
   - Top bar: "Quest List", ☾/☀, ⚙.
   - "Your rank" card: rank name with a highlighter swipe, a "LV n" black badge, a thick outlined XP bar, and "x / 150 XP · next rank at Lv N" (just "x / 150 XP" for Legend).
   - "SECTIONS" list of outlined boxes. Each shows its name and "N late · M open", with "N late" in red and left out when 0. Locked sections show 🔒 and "locked", with no counts.
   - A yellow "+ NEW SECTION" button at the bottom.
   - The permission banner stays, restyled red-outlined.
2. **Section**
   - Header: back, the title with a highlighter swipe, ☾/☀, the LV badge, the rank, and the XP bar.
   - A sort chip that opens the sort menu, an outlined popup with a ✓ on the current choice and the line "Late tasks always stay on top."
   - Cards in order: late tasks first (oldest due first), then open tasks in the chosen order, then a collapsed "DONE (N) ▸" group.
   - The checkbox stays on each card, at the left, ink-outlined.
   - "+" adds a task.
3. **Task editor**
   - The same fields, restyled, plus a priority row with three tappable dots (Low, Mid, High) and an "Auto (AI)" option.
   - Builder's call: there is one Auto switch covering difficulty and priority together. Picking either one by hand turns Auto off. Whatever was not picked keeps its current value, which is mid for a new task.
4. **Settings, Alarm screen, dialogs:** restyled in the same language. The alarm screen gets large ink text, the priority dot and the three buttons styled as chunky outlined buttons, with Mark done as the yellow primary.

### Priority and Gemini

- **One call returns both values.** The prompt asks for difficulty 1–5 and priority 1–3 (1 low, 3 high), replying with two digits separated by a space, e.g. `3 2`.
- **What the prompt sends:** the title, the notes, and the due date relative to now ("due in 3 days", "due in 5 hours", or "no due date").
- **Parser:** `Gemini.parseRating(String json) -> int[]{difficulty, priority}` or `null`. It takes the first digit 1–5 as difficulty and the next digit 1–3 as priority. If only a valid difficulty is found, priority is 2. Replace `parseDifficulty` and keep the same failure rules.
- **When rating fails:** the task stays saved as difficulty 2, priority 2, unrated, and is retried as now.
- **When rating succeeds:** if the task is still unrated, both values are written.
- **Fixes to keep:** `thinkingBudget: 0` and the 8 s timeouts stay.

### XP, levels and ranks (pure Java, JVM-tested)

- `Xp.levelOf(total)` returns level `1 + total/150`, into `total % 150`, and needed `150`.
- `Xp.rankOf(int level) -> String`, using the thresholds above.
- `Xp.nextRankLevel(int level) -> int`: 21, 41, 71, 101, or -1 at Legend.
- Rank-up detection compares `rankOf` before and after a tick, the same way level-up is detected now. A rank-up shows a dialog; a plain level-up keeps the toast.
- Level changes for existing users: XP totals are unchanged and levels are recomputed. Someone at 310 XP goes from level 2 to level 3.

### Sorting (pure Java, JVM-tested)

- `TaskOrder.arrange(List<Task> open, String mode, long now) -> List<Task>` handles open tasks only. Late tasks come first, sorted by `dueAt` ascending. The rest follow by mode:

  | Mode | Order | Ties |
  |---|---|---|
  | `priority` | priority descending | due date ascending, tasks with no due date last, then id |
  | `due` | due date ascending, no due date last | priority descending |
  | `newest` | `createdAt` descending | — |
  | `oldest` | `createdAt` ascending | — |
  | `xp` | xp descending | due date ascending |

- `TaskOrder.lateLabel(long dueAt, long now) -> String` returns "N days late" for 24 h or more, otherwise "N h late", with a minimum of "1 h late".
- The sort choice is stored in SharedPreferences `settings` under key `sort_<sectionId>`, default `priority`.
- `Db.listTasks` keeps returning open-then-done. SectionActivity hands the open part to `TaskOrder.arrange`.

### Tests to add or update (JVM)

- **XpTest:** rewritten for the flat curve: 0 → L1 0/150, 149 → L1 149/150, 150 → L2 0/150, 3000 → L21. Add `rankOf` at each boundary (20/21, 40/41, 70/71, 100/101) and `nextRankLevel`.
- **GeminiTest:**
  - `"3 2"` → {3, 2}
  - `"Difficulty: 4, priority: 3"` → {4, 3}
  - `"5"` → {5, 2}
  - `"7 2"` → null
  - empty → null
  - not JSON → null
  - no candidates → null
- **TaskOrderTest:**
  - late tasks first in every mode
  - the order for each mode
  - tasks with no due date last in `due` mode
  - tie-breaks
  - `lateLabel` at 30 min, 5 h, 26 h and 49 h

## Left to the builder

- Exact dp values, spacing and the ripple and pressed states.
- How the sort popup is built: a custom PopupWindow or a styled dialog.
- How the theme is re-applied across activities, within the rule above.
- Whether the priority dot is a drawable or a tinted View.
