# Always-on rules — anti-superficial execution (Jeyb/balance repo)

**Read this file before any edit. Run the delivery gate before any "done" claim.**
Canonical gate: `tools/habit_guard/check_delivery.py` (module: `tools/habit_guard/habit_guard.py`).
The same rules live at workspace root (`/home/user/AGENTS.md`). If this file is missing, stop and recreate it from the workspace copy before doing task work.

## Why these rules exist (past failures — do not repeat)

1. Official bank logos were deleted and replaced with drawn glyphs instead of fixing their presentation. (Rejected by user.)
2. Animations were declared "very smooth and beautiful" from CSS numbers alone, never seen running.
3. CI-green + APK-built was reported as quality. A build succeeding proves compilation, not correctness of experience.

## Mandatory workflow, in order

### 0. Manifest first (before coding)
Create `delivery_manifest.json` at repo root (start from `tools/habit_guard/delivery_manifest.example.json`).
Write the task, surfaces you will change, and acceptance criteria **before** editing. Retro-fitted criteria at the end are formalism — the gate treats missing/unverified criteria as blocked.

### 1. Never remove official assets to dodge a presentation problem
- Official assets: `res/drawable/bank_*.xml`, `BankIcon.java`, launcher icons (`ic_balance_*`, mipmap launcher), brand strings.
- Fix framing instead: padding, clipping, background tile, scale type, dark-mode ink.
- Deletion/replacement only with explicit user approval, recorded in the manifest: `asset_removals[].approved_by_user = true` + reason. Undeclared official deletions = gate BLOCKED.

### 2. Operationalize vague quality words before coding
Words like "very smooth", "beautiful", "exact", «زیبا», «خیلی نرم» are not criteria.
Convert them into measurable checks first: durations (ms), easing curves, distances (dp), frame counts, before/after screenshots.
Each criterion needs a `metric` field. Vague text without a metric = gate BLOCKED.

### 3. Read-before-edit
Open the current version of every file you will edit, plus the prototype/reference source, and list them in `files_read`.
No blind anchor/script patches on unread code. After any scripted edit, re-read the full `git diff` before committing.

### 4. Visual verification is mandatory for UI work
- Run the app (emulator/device) or capture screenshot/video evidence **per changed surface**.
- Code reading is not verification. CI/build is not verification. If you cannot capture evidence, the item stays `UNVERIFIED` — say so plainly, never phrase it as done.
- Evidence goes in the manifest (`kind`, `path`, `surface`, `captured_from`) and the files must actually exist.

### 5. Prototype fidelity = source + render comparison
When the task says "match the prototype": inspect the prototype source **and** compare renders per surface (`screenshot_compare` evidence). Source-code numbers alone do not prove fidelity.

### 6. Delivery gate before the final message
Run:
```
python3 tools/habit_guard/check_delivery.py --manifest delivery_manifest.json --repo .
```
- Exit 0 / `COMPLETE`: you may report completion, separating Build vs Visual vs unverified remainder.
- Exit 2 / `BLOCKED`: your final message must say BLOCKED/UNVERIFIED and list the gate's reasons. Never soften a blocked gate into "done", "fixed", or "beautiful".

### 7. Honest reporting
Separate three things in every delivery report: (a) build result, (b) visual verification result, (c) still-unverified items.
List limitations explicitly. If a claim was not verified, label it unverified — do not bury it in confident wording.
