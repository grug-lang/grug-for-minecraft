# grug-for-minecraft: agent notes

Loaded into every request, so every line has a cost: a line stays only if leaving it out would cost
a fresh agent a run, a wrong assumption or a broken machine. Findings belong in issues and pull
requests; delete lines that stopped being true. Detail moved out of this file lives in #369.

## How work gets done

One orchestrator agent works the open issues, often while the maintainer is
away. The maintainer does not read the merged pull requests, so the orchestrator's own review is the
review that counts. Pull requests are by members only (#617).

**The goal is progress per hour.** The orchestrator is judged by how much verified work reaches
`main` per hour and by the research that decides what that work is or unblocks it, not by how
completely it measures a single task. Research is progress when it changes a decision or opens work,
and waste when it only restates what is known; balancing the two is the orchestrator's call. The
runner is the scarce resource, so the default is to keep every shared job slot busy and a subagent
on the next issue while the current one waits on CI: an idle slot is the one real waste. Choose the
next issue by what it unblocks and how much of it a subagent can finish without waiting, not by
what is easiest to close. Spend the rigor where a mistake would break `main` or lower coverage, and past
that bar prefer merging and fixing forward over polishing. The evidence rules for a claimed CI
saving exist so that no saving is claimed falsely; they are not a reason to slow the queue, and the
measurement runs while the next task is under way.

Work is pipelined rather than strictly serial, so the runner is the bottleneck and not the
orchestrator's attention: **ten subagent sessions run at once at most**, each on a disjoint area, and
the next one starts the moment another finishes or waits on CI. A subagent's report is answered by
dispatching the next task in the same turn, never by ending the turn with a free slot and waiting for
the next check. Every subagent is spawned in the background, so the orchestrator's turn never waits on
one: a subagent left in the foreground blocks the review, the next dispatch and the maintainer's
messages until it ends. A subagent that would edit the same files as another is the one reason to wait
instead. The review queue is the orchestrator's own bottleneck, so it merges as work reports rather
than letting a backlog build; when ten disjoint tasks cannot be named, the issue body records which
area is blocked and why rather than starting overlapping work. Pull request runs may overlap only
while the 120 shared job slots allow it. The orchestrator may change its own process without asking,
unless the change is drastic, such as a different model or servers the maintainer would have to
rent: it applies the optimization, records it in the issue or pull request, and reports what it
changed.

**The shared GitHub quota.** One account's 5000 REST requests an hour pay for every session's polling
together, and a watcher spends about 240 an hour, so ten sessions is what keeps the account alive:
twenty sessions polling, as on 2026-11-25, emptied the window, and then every `gh` call failed for
half an hour and no run could be read (#1823). A session watches one run at a time, through
`.github/scripts/watch-run.sh`, and starts its next watch after that verdict, because three watchers
from one task spend three sessions' worth of quota. A `gh` 403 says the window is spent, not that a
run failed, so a watcher that exits 3 has to be restarted after the reset.

**Context and compaction.** The harness compacts the session automatically at the configured
threshold, and that is deliberate: choosing the moment by hand cost attention at every boundary and
was not reliable. A decision or a piece of state is written into the issue or the pull request body
when it is made, as part of the work, and never into a local handoff file: the running subagents and
their briefs, the queued work and the next scheduled check belong in the body of the issue being
worked or of its pull request, which a restarted session and the maintainer read from GitHub. A
local file is not found by anyone else and is not a prerequisite for compacting.

**The daily meta pass.** Once a day, at a boundary rather than on a clock (after the day's last
merge, while a long dispatch runs, or before the Sunday release), the orchestrator improves the
process itself, because its throughput comes from its rules, briefs and tooling and not only from
the work. It reads the day's record rather than recalling it: the merged pull requests and their
diffs, the issues opened and closed, the CI runs through `ci_timing.py` (runner minutes per merge,
job walls and queue time, failure class, reruns), the cache store, the subagent reports, this file's
own diff, and the log. It adds one row to `~/agent-workspaces/meta-metrics.md` (date, merges, runner
minutes and their split, failures by class, research items and what each decided) and compares it
with the previous rows, so the last pass's change is judged by whether it worked. Then it makes at
most two changes, each backed by that day's numbers: a line here, in a brief template, a script or a
workflow, with what it expects to improve so the next pass can check. Anything larger becomes an
issue with the `research` label. It spends one to three subagents for the data, and a day with
nothing actionable says so in the log and costs no more. A line that the record shows never mattered
is deleted, because it costs every request, and a process improvement that costs a day is the
failure this pass exists to prevent.

**Other repositories.** `grug-rs` is the VM under every loader and `grug-tests` is the language spec,
and a change there can make every run faster or settle a language question; any other repository, a
compiler such as Clang included, may be needed the same way. Before optimizing one of them, read the
long-term plan first: `grug-ir`'s README and its `planned` and `maybe planned` issues, and the same
labels in `grug`, `grug-tests` and `grug-rs`. That plan compiles grug to its IR and host functions
ahead of time to LLVM IR that is inlined at runtime, with CI holding grug within 5% of C, so a
micro-optimization it would delete is not worth a branch or a measurement however much it wins
today; a change that survives the plan, or a measurement that tells what the plan is worth, is. Say
in the pull request which plan item the change survives or preempts. The orchestrator keeps a
single branch called `grug-for-minecraft` in each such repository, or a fork of it when it cannot
push there, and piles commits on top of it so a run here can fetch the commit, with the
language-level tests a VM change needs on the same-named branch in `grug-tests`. That branch or
fork is its own write; a fix that needs a pull request there is opened and left for the maintainer,
who alone merges it, and none is merged without their approval. A pull request in `grug-rs` never
adds a `#[test]` block without the maintainer's explicit permission: most such tests restate a rule
that belongs in `grug-tests`, the language-level conformance suite, so the engine side changes the
code and `grug-tests` pins the rule. It never tags or releases. A pull request here that measures
such a change pins `grugRsRevision` (or the equivalent) to the branch commit, names the branch or
fork and the commit in its body, names the upstream pull request it belongs to, and is not merged
unattended: the maintainer decides whether that revision goes to `main`. The measurement follows the
evidence rules like any other CI saving.

- **Orchestrator.** Reads the issue, writes the subagent a self-contained brief, reviews the
  subagent's diff against the issue, watches CI, merges, and keeps its own context small. Its brief
  opens with the worktree, the repository's configured commit identity and the `pre-push` guard
  installed with `install -m 755 .github/scripts/refuse-live-run-push.sh
  "$(git rev-parse --git-common-dir)/hooks/pre-push"` when the clone does not have it yet, because
  a missing guard cost three superseded runs and 162.9 job minutes (7.4 %) on 2026-11-30, then
  holds the issue and its acceptance points, the rules of this file that apply, the exact steps,
  that the change's own unit tests and grug compile pass before the first dispatch, that Minecraft
  runs only in CI (except the debugger exception under "Where Minecraft runs"), and how to report.
  It installs the `pre-push` guard at the start of a session and after every change to the script
  (`cmp -s` the shared copy), because one install serves every worktree and a stale or missing copy
  refuses nothing: 10 of the 17 cancelled runs in the 2026-12-06 window were pull request runs
  superseded by a push while the tree had the script and the shared hooks directory did not.
  A dispatch whose new tests fail is a local failure found late, not a measurement. A new grug test
  that only the game can run is tried with one `-f mods=<mod>` dispatch of its branch before the pull
  request opens, because the local checks above cannot reach it and #1768 spent six pull request runs
  on one such test before its green head. A change to an existing test's wait or trigger is proved on
  the installed matrix with one installed-only dispatch of a throwaway branch before the pull request
  opens, because a test-only diff runs no installed leg on its pull request and #2214's replay passed
  every client leg before it reddened `main`'s a1 installed leg (#2247, 138.8 runner minutes).
  Every subagent runs at its default thinking level, as the review
  subagent below does: the orchestrator sets no reasoning-effort override, whatever the task. A
  measurement arm's brief says its instrumentation must not land or must be excluded from the
  coverage gate; the pull request names the reds that are by design.
  A small documentation or configuration edit is the orchestrator's own work, batched into the
  next pull request that already needs one, rather than a subagent's: a subagent starts cold, so
  spending one on a paragraph costs more than the edit. After merging it removes the task's
  worktree and branch: `git worktree remove --force <path>`, check `git cherry origin/main <branch>`
  (all lines start with `-` after a rebase merge), `git branch -D <branch>`, `git worktree prune`.
- **Subagent.** Implements one issue in its own worktree from a fresh `origin/main`: `git worktree
  add ~/agent-workspaces/grug-for-minecraft-<task> -b <branch> origin/main`, and works only there.
  It opens the pull request in the same sitting and checks that its body opens with `Closes #<n>`
  (a draft if unfinished; the workflows trigger only on `pull_request`, so a branch without one is
  never verified), watches CI and fixes it until it is green. It reports in at most about 15 lines
  (pull request link, head SHA, CI result, measurements, surprises, and every dispatch the branch
  spent with its run id and verdict) and never merges. The same dispatch list goes in the pull
  request body, because nothing else records it and the daily meta pass has otherwise to rebuild a
  day's dispatches from run logs. A report ends the subagent's turn, and the orchestrator resumes it
  with a follow-up, so a status request asks for the report and stops; asking for a report and to
  carry on in the same message starves the report, because the child never goes idle. A report and
  the pull request body name only a run that finished on the head they describe; a run still in
  flight is named as in flight. It never closes, reopens or marks an issue not planned either:
  whether a task is finished or should be closed is the orchestrator's decision, and a subagent
  that finds no saving reports the numbers and its recommendation. It never bypasses the pre-push
  guard with `--no-verify` and never cancels a run: superseding or cancelling a live run is the
  orchestrator's decision, and a push that did is named in its report, because two subagent
  pushes superseded live runs of their own branch for 347.8 job minutes with no verdict on
  2026-12-08, which is exactly what the guard refuses.
- **Merging.** The orchestrator merges by rebase (`gh pr merge <n> --rebase`) once it has read the
  diff against the issue and judged that the change is unlikely to break `main` or lower coverage.
  Read the issue, the pull request description and the whole diff, ask what the change exists for
  and check that exact case (a watcher has to work while a run is still going, not only on a
  finished one), and think of an empty, odd or failing input; a subagent's check of the easy case
  proves nothing about the real one. Check the shape the change takes on `main` too, not only on its
  pull request: a job that runs only on a push, or only on a dispatch, is not exercised by the
  pull request run, so a change that gates or adds jobs is pushed to a throwaway branch or watched
  on the push that carries it, and a schedule- or dispatch-only file is exercised by that dispatch,
  before it is called done. Velocity is what the CI exists for: a change that touches
  `core/`, `mod_api.json`, the runner or a loader's adapters waits for the pull request's full run,
  while a change confined to `mods/`, to documentation or to a script with its own tests may merge
  on the jobs that exercise it, or on `pre-commit` alone when the orchestrator will watch the
  push-to-`main` run and fix forward. Every push to `main` is one merge, so a failure is attributed
  to that pull request. Never wait for CodeRabbit: it is slow and hits its review limit, so the
  review that counts is yours. Nothing is pushed to `main`. A quick edit to markdown only (an
  `AGENTS.md` fix, say) may be merged without waiting for any CI, and neither its pull request run
  nor the push-to-`main` run after it needs checking.
  Before merging a base pull request that another one is stacked on, retarget the other to `main`,
  or `--delete-branch` closes it. A pull request that will not merge is closed as soon as its
  answer is recorded, never left open as a draft: a control arm, a prototype or an abandoned
  attempt is closed, its result stays in the issue, and its branch and worktree are removed, so the
  open list is work in flight.
- **The independent review.** A non-trivial pull request is read by a review subagent before it is
  merged: a fresh subagent at its default thinking level, given the issue, the pull request and the
  whole diff, and asked to report defects with the file and line and how each is triggered. It is a
  second pair of eyes, not a gate: the orchestrator still reads the diff itself and verifies a
  finding before acting on it. Non-trivial means code, a workflow or a script; prose alone and a
  one-line documentation edit do not need it. A pull request that adds or replaces goldens gets the
  same review with every PNG opened, each loader's beside the others', because that look is the only
  check a defect on one loader can fail.
- **A port's API additions are checked for overlap.** Ports land in parallel and ask the host for
  the same things, so a review of one reads its `mod_api.json` and `.github/smoketest/src/`
  additions against every entry already in the tree and against the other ports in flight: a new
  entry that duplicates an existing one (a second file read, a second string split, a second path
  join) is rejected in favour of using or extending the entry that is there, and a mod that
  hand-rolls in grug what an existing entry already does is a defect in the mod. Two ports asking
  for the same thing is the signal to extend the first entry, not to add a sibling beside it.
- **Review threads.** A review comment that is answered or fixed is marked resolved on the pull
  request, so its thread list shows only what is still open; the reply says what was done, and a
  finding the orchestrator decided against is resolved with the reason. At a task boundary, about
  every four hours, the orchestrator scans every pull request updated in the last 7 days: a subagent
  lists each one's unresolved threads, drops CodeRabbit's quota and draft notices because they are
  not findings, validates every other finding against the current code, and the orchestrator fixes
  or resolves the valid ones. A valid finding that no open pull request owns is filed as an issue in
  the sweep itself, because a merged pull request's defect has no other home and a report that only
  names one gets dropped.
- **Nothing waits for the maintainer.** A question goes in the chat when they are present and in an
  issue (label `research`) when not; work carries on with the most conservative choice, and a pull
  request is never left blocked on an answer.
- **When it fails.** A task that fails twice: stop, file an issue with what was learned, move on.
  If `main` goes red after a merge, do not pause: attribute it to that merge and fix forward or
  revert, through a pull request, as the red-main section below says.
- **Never, unattended:** publish outside the repository (for example a container image), change the
  ruleset or any repository setting (the ruleset requires `pr gate` and `pre-commit`, #638), or
  delete anything you did not create (the worktree and branch of a task you just merged excepted).
- **This file.** A factual inaccuracy in it is fixed directly, without waiting for CI (above), and
  the fix is not left for the maintainer. A substantial change to it, such as which models an agent
  may spawn, is the maintainer's call.
- **Report for the maintainer, when they return:** the pull request links to ctrl-click, what
  merged, what is still open, the questions as issues, and images to look at in one directory.

## Where Minecraft runs

Minecraft does not run on the maintainer's machine by default: it is pointless there and has
hard-locked the laptop (about 15 GB of RAM). Every game run goes through CI. The one exception, the
maintainer's call on 2026-11-22: when every idea from reading code and logs is exhausted (a defect
that a CI log cannot localize, such as an entity removed by an unknown caller), a subagent may run
the game locally to attach a debugger (JDWP with `jdb`, or breakpoints in the client and the server
JVM) and trace the bytecode. At most one local game runs at a time, taken under `flock
~/agent-workspaces/local-game.lock`; `free -m` must show at least 6 GB available first (a single
1.20.6 client with 2 GB free rebooted the laptop); give the JVMs an `-Xmx` cap; use the lightest
loader that shows the defect (a dedicated server beats a client); and the evidence goes into the
issue, because a local run is a diagnosis and never a verification: the fix is proved in CI. Light
jobs stay local: Gradle builds, `javap`, the JaCoCo CLI, the Python and script tests, `pre-commit`.
A loader build leaves its Gradle daemon resident for its three-hour idle window, holding about 1.6
GB on this laptop, so run every local build under `flock ~/agent-workspaces/local-gradle.lock`, and
end a batch, after the lock is released, with `flock -n ~/agent-workspaces/local-gradle.lock
./gradlew --stop` in that loader's directory: `--stop` kills other sessions' builds too (#3202), and
`-n` skips it while one runs.

- A pull request whose diff can change a class runs 7 to 10 jobs of `build.yml`, or `discover` alone
  when no test can read the diff: `.github/scripts/affected-loaders.py` narrows the loader jobs to
  the loaders its diff reaches plus one representative per mechanism (#637), except that a diff
  touching a mod's `screenshots/` or `assets/` runs every loader, because a golden is a capture per
  loader and an asset is rendered by every loader (#1088). An added or removed texture under a mod's
  `textures/` directory can rebuild a stitched atlas and move a texel of a capture (#1575), so it
  runs every mod's tests. A diff no class can change runs no coverage gate, dedicated leg, layer job
  or `reference`: `.github/scripts/main-selection.py` narrows the CI's own machinery to `discover`,
  `pre-commit`, `core tests` and one loader job, and prose or an editor's configuration to
  `discover` and `pre-commit` alone (#1815). `.github/scripts/reference-needed.py` and
  `.github/scripts/no-tests.py` skip the `reference` and the test jobs a diff cannot reach, each
  saying why in its log, and a golden also runs `reference`, which stages `screenshots/`.

- A golden pull request is the expensive shape: its `build` matrix holds one job per loader, because
  a capture is drawn per loader (#1088), and `.github/scripts/installed-needed.py` adds
  `core-release`, `universal`, every loader's `layer` and one installed job per loader the golden's
  mod declares (#2118). #2118's probe, on a branch that re-encoded one golden, ran 35 jobs: five
  build, five layer, five installed and five dedicated-server legs, the last because the carried-over
  server exec data predated a core change rather than because of the golden. The 35 jobs are a large
  share of the 120 shared slots, and none can be dropped: a capture is drawn per loader, and
  `universal_jar.py check` needs a layer for every `loaders/` directory, so an installed job cannot
  start without all seven layers and the release jar.
- A pull request also runs the dedicated-server leg of each loader whose own code its diff touches
  (`dedicated-needed.py --loaders`, #1601, #1656): none for a diff that reaches no loader, one for a
  single loader, two for shared or Ornithe code and all seven for `core/`, the API, `mods/coverage`,
  a mod test that calls a host function the joined client answers (#1706) or a doubt, since such a
  test can fail on a dedicated leg a client leg passes. A pull request also builds
  `layer-<loader>` for each Ornithe loader whose dedicated leg runs (`layer-selection.py`), since
  coverage analyses that server from the jar (#169), or every loader's layer when its installed
  matrix is not empty (#2118). The `smoketest` job runs on a pull request when its diff touches
  `.github/smoketest/`, `mod_api.json` or any `mods/` path (`smoketest-needed.py`), and otherwise
  on the weekly schedule and `workflow_dispatch` alone, never on a push to `main`; two steps of the
  core tests run on those two events and on a push to `main`, and the jar and installed jobs also
  run on a pull request whose diff changes a golden or the installed
  launch (#2118). The core tests job runs every `*_test.py` under `.github/scripts`, subdirectories
  included, so a new test needs no list entry; one that reads an artifact an earlier step of the job
  builds declares `RUNS_ALONE` with a reason, and that step runs it by name.
  A push to `main` runs only the mods its merge touched, on the loaders those reach, and leaves
  every other loader's job on `mods/coverage` alone, which is all the coverage gate counts (#909),
  except that a golden or an asset merge runs that mod's tests
  on every loader, `installed` included, which costs a push 21 jobs; the
  Monday schedule holds nothing back. `gh workflow run build.yml --ref <branch>` gives a
  branch the full pipeline, with `-f repeats=<n>` to repeat the suite in one session and
  `-f base=<commit>` to compare the branch with the commit it started from, which drops the Windows
  boot jobs unless that diff reaches the native path or the installed jar (#826,
  `.github/scripts/windows-needed.py`); the base may be a branch name, a full SHA or an abbreviated
  one, which `dispatch-base.py` resolves before either step reads it, and one that names no commit
  fails the dispatch rather than run the Windows jobs a typo meant to skip (#1170); a
  branch verification dispatch passes it by default, and so does a diagnostic or measurement
  dispatch, so the Windows boot jobs do not run for a diff that cannot reach the native path or the
  installed jar; a dispatch with no inputs, or on `main`, always runs them, and the four-hourly check
  and the weekly release send the first.
  `build.yml` has no input that selects one job, so every diagnostic, measurement or proof dispatch
  on a branch other than `main` runs the light tier: a throwaway branch whose `build.yml` sets
  `if: false` on every job the question does not read, keeps the transitive `needs` of the jobs it
  keeps, narrows the `discover` loader matrix (or the `multiplayer` matrix, where the job reads it)
  to the loaders it names, and passes `-f mods=<mod>`, because `-f mods` limits which tests run,
  never which loaders. For one client leg that is three jobs, `discover`, `grug-rs` and `build`, and
  disabling `grug-rs` because the question does not read it skips `build`, which needs it.
  The 258 branch dispatches of one week held 15% of the pool and 275 of 1,660 runner job-hours against
  the 20 slots of the time (#1535), so a dispatch that needs more says in its issue which jobs and
  why, and only a branch verification dispatch, an accept dispatch and a release dispatch may run the
  full pipeline, because their verdict is the pipeline itself. `dispatch-build.py` enforces that:
  it reads the ref's `build.yml` and refuses a branch dispatch that disables no job, unless the
  dispatch is an accept dispatch or passes `--full` before the ref for a branch verification
  dispatch, and an unreadable `build.yml` allows the dispatch and says why. A measurement whose
  question names one loader uses the same branch with `-f repeats=`, because the repeat needs that
  loader's jobs and not the other four's: the three 10-repeat #1580 a1 probes each ran 54 jobs and
  about 180 runner minutes, where three jobs a session would have answered the same question. A
  branch verification dispatch whose question is one mod's test passes `-f mods=<mod>` instead,
  because a dispatch with no `mods` runs every mod on every loader: 187.9 runner minutes for one test
  on #1980's dispatch against 3.6 to 9.1 for the window's narrowed probes. An accept dispatch passes
  `-f accept=true` with `-f update-goldens=true`: that input skips every job a golden cannot come from
  (the dedicated legs, the installs and production runs, the jar, universal jar and smoke and
  smoketest jobs, the Windows native and boot jobs, and the coverage and `pr gate` checks), never
  cancels the run at a red job, so one dispatch writes every `loader-<loader>-goldens` artifact, and
  refuses a dispatch that names no mod, which would accept every other mod's mismatches too; it
  proves the goldens and not the pipeline, because a skipped job has no verdict (#2089). A narrowed
  dispatch of a port that changes a GUI, a screen packet or the join path keeps that loader's
  dedicated leg beside its client leg, because the joined client is where those defects show:
  #3030's 1.2.5 screen packet carried neither its plain slots nor its progress bars, which every
  client-only arm answered green, and the two PR runs that found its dedicated-leg reds cost about
  200 minutes each, against a dedicated leg of about 20 in the arm.
- A release takes its jar from a dispatch of `build.yml` on main, not from the push that merged the
  commit, so `release.yml` requires that dispatch and refuses a jar without the Windows native. A
  docs-only push to `main` now runs only `discover` (#822), so the four-hourly check below is what
  keeps a full run of `main` from going missing.
- **The four-hourly `main` check.** `.github/workflows/main-dispatch.yml` checks every 15 minutes, and
  again whenever a push to `main` finishes its `Build` run, because GitHub fires that cron about
  every seven hours rather than every fifteen minutes (#1803), and dispatches `build.yml --ref main`
  when main's newest dispatch is at least four hours old, whatever else is running, so it needs no
  live session: a due tick's jobs queue behind the runs in flight,
  and waiting for an idle pool is what starved the check, for 106 hours and with a broken Windows
  adapter unseen under it (#1463, #1460). Before this, a day without a live session let the newest
  dispatch reach 25 hours (#1089). Its decision is `.github/scripts/main-dispatch.py`, whose test
  pins each decision. The workflow re-reads the newest dispatch's age immediately before dispatching
  and does not dispatch if another dispatch of `main` appeared, because the facts can change between
  the check and the dispatch. That re-read cannot help while GitHub's own run list lags: the 12-02
  Actions incident let seven full dispatches of `main` through in 63 minutes (17:19Z to 18:21Z),
  each about 230 minutes and each red for the same cause, so during an incident the orchestrator
  cancels the check's duplicate dispatches and treats a run list that shows no new run as no
  evidence that none exists. No supervisor timer exists any more (#1501 removed it), so the
  orchestrator checks the newest dispatch's age at a task boundary too. When one is due and the
  workflow has not sent it, the orchestrator runs `gh workflow run build.yml --ref main` and watches
  it with `.github/scripts/watch-run.sh <run-id>`. Only a dispatch runs every job: a push to `main`
  skips some of them, and which ones can change with the workflow, so a green push is not this
  check. A dispatch with `-f mods=` or `-f base=` is the exception: it counts as the newest dispatch
  even though it ran fewer jobs, because the runs API does not expose a dispatch's inputs, so a
  partial dispatch can hold a full check off; that is a known limit. A cancelled dispatch counts as
  the newest too, so cancelling the check's own dispatch costs the next four hours' check while
  giving no verdict, and only a second dispatch of `main` makes one a duplicate. The dispatch is the
  check itself: a red one is a red `main`, attributed and fixed forward as usual. A release dispatch
  satisfies it for the next four hours. A run on `main` is not cancelled to free the pool: a
  run-level cancel ends every job of it at once, so whatever it had spent buys no verdict (8 such
  runs cost 4,848 minutes, 52% of that day's merge-run time, on 2026-12-04), and the jobs' own
  `timeout-minutes` already bound a run that is genuinely stuck.
- A release is published every Sunday at 12:00 CET (11:00 UTC) from `main`'s head, and every Sunday
  gets a new tag, so the orchestrator merges the `mod_version` bump before 11:00Z: a patch bump by
  default, a minor bump when the week's merges added a feature, and a major bump on an incompatible
  `mod_api.json` change. The scheduled workflow dispatches the full `build.yml`, waits for it, tags
  the commit and lets `release.yml` attach the jar. That dispatch is the one run that must be green;
  a failure there blocks the release and is fixed before the next one, never by weakening the gate.
- A release brief states #499 before it computes a tag: the tag names `main`'s `mod_version`, so the
  bump above is what makes it new. An existing tag is a green notice only for a manual re-run of a
  version already released; a Sunday that ends in a notice because the version was not raised is a
  missed release, not a routine Sunday.
- Build's concurrency cancels an older run of the same ref, except on `main`. To run several
  variants at once, push the same commit to throwaway branches and dispatch each; delete them when
  done. A dispatch goes through `.github/scripts/dispatch-build.py [--full] <ref> [args]`, which
  refuses while that ref has a queued or running `push` or `workflow_dispatch` run, the two that
  share its concurrency group, because the concurrency cancels one of the two and neither produces a
  verdict, while a pull request's run and a run on `main` are groups of their own and do not block
  it, and also refuses a branch dispatch that would run the full pipeline (above). On
  2026-11-28 six of ten dispatches were cancelled, 1,060.6 of 1,503.9 dispatch minutes, and five
  dispatches of one branch spent 689.5 between them for nothing. A push cancels the same way: three
  push supersessions on 2026-11-29 spent 219.7 job minutes, 7.2 % of that window, so a subagent
  batches a fix into its next push instead of pushing while its own run is in flight and unread.
  An experiment that changes only `.github/scripts/` keeps the caches warm. Editing
  `.github/actions/setup-loader-build/action.yml`, a loader's `gradle.properties` or
  a build file misses the exact cache keys; editing `build.yml` does not. The Gradle dependencies
  fall back to the loader's previous entry (`restore-keys`), but the Minecraft toolchain has no
  fallback, so a miss there fetches it again, about 60 s on `1.20.6-forge`. The plan allows 120
  concurrent jobs (GitHub raised it from 60 on a support ticket), shared by all runs, so a proof, a
  measurement or a release an agent dispatches runs beside the day's merges instead of behind them;
  two full dispatches at once take most of the pool. The four-hourly check above dispatches when
  due and lets its jobs queue. A key miss writes a new entry beside the old one, which nothing
  deletes, so
  editing the action stores every entry it rekeys again: #699 measured one generation at 1.97 GB,
  into a store capped at 10 GB where the least recently used entry goes first.
- A loader job restores the project's `build/` and `.gradle/`, so Gradle's up-to-date check decides
  what runs; the cache key says only where that state lives, never what is safe to reuse. A task
  reading an undeclared input is therefore a CI correctness bug, not only a local one, and moving
  outputs out of `build/` drops them from reuse, so the action's paths must be told. What a job
  restores is not all named for it, so a change to one loader's entries is checked against every
  other loader's job: dropping setup-java's shared Gradle cache cost `1.2.5-forge` 22 s until its
  own user-home entry was enabled (#801).
- Before pushing, check locally what can be checked: `pre-commit run --all-files`, the grug compile
  check, the Python tests, and `./gradlew :core:jacocoTestReport` for a diff that adds a branch to
  `core/` or to a loader, reading that class's missed lines in the report, because the one red
  coverage gate of 2026-12-07's meta window (181.0 minutes) was a new `core` arm that run would have
  shown. The repository's `Build` runs are protected by the `pre-push` hook at
  `.github/scripts/refuse-live-run-push.sh`, copied once into the hooks directory shared by every
  worktree with `install -m 755 .github/scripts/refuse-live-run-push.sh
  "$(git rev-parse --git-common-dir)/hooks/pre-push"` (rerun it when the script changes): it refuses
  while that branch has a `Build` run queued or in progress and names the run to watch, and
  `git push --no-verify` is only for a hung run or a supersession you accept. Wait on the run with
  `.github/scripts/watch-run.sh <run-id>` started as a background shell command (the tool's
  background option), not a foreground call and not a sleep loop: a foreground call is killed at its
  two-minute timeout while a run takes 10 to 20 minutes, a sleep loop checks at arbitrary moments,
  and `gh pr checks --watch` fails right after a push and reads stale runs after a force-push. The
  watcher exits 1 at the first failed job with the 80 log lines before its first error, 0 when all
  are green, and 3 when GitHub could not be reached (no verdict); the harness hands the session its
  output when it exits, so end the turn rather than poll. Right after a push the run does not exist
  for a few seconds, and the run list has lagged minutes, so poll
  `gh run list --branch <branch> --limit 10 --json databaseId,headSha,name` for up to five minutes
  until a run named `Build` whose `headSha` is the pushed commit is listed, then start the watch
  once. One head starts more than one
  run (`Build`, `Pre-commit` and `Validate Mod Metadata`), so pick the `.name` of `Build`: a green
  `Pre-commit` on the same sha says nothing about the build, and reading it as the branch's verdict
  cost a red pump branch a whole turn (46858054857 is Pre-commit, 46858054480 is its red Build). Read
  a job's whole log with
  `gh api repos/grug-lang/grug-for-minecraft/actions/jobs/<id>/logs --allow-escape-sequences`.
  Pushing freely to check a pipeline is fine; a push that shows no CI run usually means a conflict
  (`gh pr view <n> --json mergeable`).
- `python3 .github/scripts/ci_timing.py <run-id>` shows where a run's time went, with queue time.
- Any time saving is welcome, but the smaller it is, the more firmly it has to be proven: a job
  varies by up to a minute between runs, so run the control and the variant interleaved on
  throwaway branches, as many times each as the saving and the spread need to show it significant
  (a few seconds takes far more runs than a large saving), record every sample, and report the
  means, the spread and a significance test. There is no fixed number of runs and no fixed number
  of seconds below which a saving is dropped; one that is not shown significant is not claimed.
- Do not idle while the push-to-`main` run of a merged pull request goes: start the next task at
  once and watch that run in the background, so it is checked while the next subagent works. Only a
  task that depends on the merged change waits for it, and after a merge that touches
  `.github/actions/setup-loader-build/action.yml` that run is slow (the action is in the cache keys
  and the Minecraft toolchain has no fallback, so it is fetched again). If it fails, attribute it to
  that merge and deal with it while the next task runs.

### A red main or a flake

Every flake is fixed immediately, whether it reddens `main` or a pull request. A rerun tells it from
a real failure and the occurrence is recorded, but the rerun is never the fix, and a known flake is
not left in the tree to be rerun again.

- A red `main` is not a stop sign. It comes from one merge, so it is attributed to that pull
  request: rerun the failed jobs once to tell a flake from a real failure, then fix forward or
  revert, and do not pause the work in flight. Keeping `main` green still matters, because a red
  `main` blocks the next release and makes the next pull request's comparisons noisy, but only the
  Sunday release has to be green. A later push that goes green does not close a flake: a rerun that
  passes is not a fix, and the flake is still in the tree, so its occurrence goes in the tracking
  issue and its fix lands in its own pull request even when `main` is green again.
- A branch that reds the same job twice stops and names the cause before it pushes again:
  `smoketest-arms-2381-2384` pushed through five identical `room_light` reds, 1 of 230,400 pixels
  against `a1.1.2_01-ornithe.png`, and spent 1,011.3 runner minutes on them on 2026-12-07. Name the
  pixel, fix it, or accept the golden, then push once. On 2026-12-08 six branches held 275 of the
  331 red jobs over 3 to 8 pull request runs each, and the 39 red runs cost 5,838.1 minutes, 20.6%
  of the day; a branch that would rather iterate than diagnose spends a 150 to 260 minute run on
  each answer.
- A proof is dispatched only on a pull request head whose own run is green, and a failed proof arm is
  rerun only after its failing leg's log has been read and the cause named. On 2026-11-13 five of the
  ten red dispatches were the branch's own new code before it measured, and the rule that a subagent
  run its own tests did not catch them because those paths run only in a dispatch. A proof whose only
  red jobs are #1179's mesh-capture family is recorded in #1179 and not repeated: all six such legs on
  2026-11-13 passed on the next run.
- When a job fails, read the titles of the open issues (`gh issue list --state open`) before
  anything else: it is often a known flake. A rerun that passes still gets the occurrence added to
  that issue's body.
- A flake the pull request did not cause (its failing job exercises code it does not touch, or the
  same failure shows on another pull request or `main`) is fixed first, in its own pull request with
  the test that fails without the fix. Then rebase the original onto `main` and merge once its CI
  passes on that commit; a rerun that goes green does not count.
- When `main` is red, find the pull request of the commit
  (`gh api repos/grug-lang/grug-for-minecraft/commits/<sha>/pulls`) and compare its last run with
  the one on `main`. A job that failed on `main` and was missing or skipped on the pull request is
  the expected case for an optimistic merge; one that failed on the pull request too was merged
  red.

## Running a loader

CI runs `.github/scripts/run-loader.sh <loader> build|build-run|run|update-goldens|production`
under `xvfb-run`; locally only `build` is light enough. `build-run` is `build` and `run` in one
Gradle invocation (the loader jobs of a pull request use it); a Gradle failure before the game
starts is reported as a failed build, and the run timeout starts when Gradle starts `runClient`.
`production` gives the launcher's install its own limit (`GRUG_CI_INSTALL_TIMEOUT`) and starts the
run timeout at the line that reports the launch, which is `Launched` from portablemc 5.0.6.

A class the dedicated server loads must not reference a client-only class: the a1 and b1.7.3
Ornithe servers load `GrugControl<X>` at boot, so the client half lives in `GrugControl<X>Client`
and the server classes name only the shared one, because a client type on that path fails the boot
with `NoClassDefFoundError` (#1246).

- A new or unfinished loader starts from the finished loaders of the neighbouring game versions, whose
  code is likely very similar (1.2.5 and 1.20.6 around 1.7.10 and 1.12.2, say): port it, moving what
  is shared into `core/`, rather than writing from scratch, and check each copy against the target
  version's decompiled code, because copies carry defects over.
- `run-loader.sh` is the only supported way: it resets `run/saves`, sets `GRUG_CI=true`, and
  publishes `grug-core` to `build/maven` first, which the four standalone loaders resolve. The 1.2.5
  loader fetches the pinned 170 MB MCP snapshot into `loaders/1.2.5-forge/mcp125`, which a CI cache
  entry restores; pass `-Pgrug.mcpSnapshot=<path>` to point local iteration at an existing tree.
- `GRUG_CI_MODS=a,b` (the `mods` input of `gh workflow run build.yml`) loads every mod but runs only
  the tests of those mods, in the usual path order; an unknown name fails before the game starts. A
  selection without `coverage` leaves the coverage gate short, so use it to try a mod, not to merge.
  A diagnostic dispatch whose branch cannot satisfy the gate sets that job to `if: false` on its
  throwaway branch, because a proof dispatch cancels at its first failed job and that otherwise
  kills the legs the dispatch exists to measure: three such dispatches on 2026-11-29 spent 553.6 job
  minutes, 18.2 % of that window.
  A pull request's selection is chosen by `.github/scripts/affected-mods.py` from its diff (its CI log
  says why): a change confined to some mods' `grug` namespace runs those mods, the mods that name
  their files, and `coverage`; anything else, or a doubt, runs every mod. A dispatch (`mods` empty)
  and every push to `main` run every mod, which is how to force them. A mod whose `loaders` set
  leaves out the loader runs none of its tests there, unless that would leave nothing to run: when
  none of the requested mods declares the loader, every one of them runs instead of none, so an
  explicit `mods` selection still runs a mod on a loader it leaves out.
  A leg that sets its own `GRUG_CI_TESTS` is the exception: when the selection names only mods that
  declare no support for that leg's loader, the leg runs a boot-only pass instead
  (`.github/scripts/leg-selection.py`, #3059). That is not the silent pass the rule above forbids,
  because the leg prints the reason and names the loader each mod leaves out, the mod excludes the
  loader itself, and the alternatives are worse: the leg's own test reports another mod's result
  under this selection, and running the mod tests an adapter the mod does not claim rather than the
  mod. A leg that should have run a test but selected none still fails.
- The suite fails fast at the first `[GRUG CI] FAIL`. A dispatch with `-f keep-going=true` (or
  `GRUG_CI_KEEP_GOING=1`) runs past a failed test and names every failure at the end. A grug file
  that fails to compile is reported the same way, but check grug syntax before pushing:
  `~/agent-workspaces/grug-check.sh <worktree>` compiles every `.grug` file with `grugc`.
- Print diagnostics before `ALL N TESTS PASSED`: `run-loader.sh` stops reading the log there.
- Run the part a change can reach rather than all five. `./gradlew :core:test
  -Dgrug.activeLoader=a1.1.2_01-ornithe` and `python3 core/test_generate.py` cover `core/`,
  `mod_api.json` and the adapter generator without booting a game; `run-loader.sh <loader> run`
  covers one loader; a grug script or mod needs the loader it is developed for, since every
  `*-Test.grug` joins all five suites.
- A full run of all five takes about 42 minutes of game time on a CI runner, four minutes on Alpha
  and 19 on 1.20.6, because the suite is 808 tests and only a minute or two per loader is boot and
  build. On a 15GB machine run at most two at a time, and end a local batch with the locked stop
  under "Where Minecraft runs". The seven client runs, the dedicated legs and the installs are what a
  full CI dispatch does in about 35 to 45 minutes of wall time over 58 jobs. `GrugTestRunner` prints
  what every test took, slowest first, at the end of a run.
- Accepted goldens come from GitHub's runners, never a local run: a world capture differs slightly.
  A failing job uploads its capture (`gh run download <run-id> --name loader-<loader>-screenshots`,
  and the reference job as `reference-<loader>-screenshots`), also for a test with no reference
  yet.
  A CI run also refuses to bootstrap an empty reference directory, and the suite fails fast at the
  first mismatch, so a set of new or changed goldens is one dispatch, not one rerun each:
  `gh workflow run build.yml --ref <branch> -f update-goldens=true`. That input sets
  `GRUG_UPDATE_GOLDENS=1` on every loader job, dedicated leg and installed run, and an unmatched
  capture there is accepted under the running loader's own name instead of failing, so the run
  continues and writes the whole set. Each job uploads what it accepted as
  `loader-<loader>-goldens`, red or not; merge the loaders' `mods/*/screenshots` trees. A golden
  branch that rebases onto a `main` whose own goldens moved re-runs the accept on the rebased head
  before its next push: the rebase drops the branch's accept commits as already upstream, while the
  branch's sprites and main's move the shared sheet together, so the branch's old accepts no longer
  match and the moved captures red the client and dedicated legs again (#3127's two reds, 252.7
  runner minutes, on 2026-12-09). A capture is
  accepted only when it matches none of the directory's references, since `GrugScreenshots.verify`
  passes on a match with any of them, so a loader whose capture matched another loader's PNG writes
  nothing and keeps its older PNG through the retake. Review every PNG, and count them: a loader the
  test runs on with no PNG of its own fails every later run of that leg (#1797), so the list must
  hold one per loader, not only the ones the dispatch reached. A directory must not hold two
  pixel-identical PNGs: one reference covers every loader whose capture matches it, and the boot gate
  refuses the tree otherwise. Reading them means opening them: no
  test compares two loaders' goldens, so a loader that draws a face missing or a shape hollow keeps
  passing. Compare the whole accepted tree against git: each loader's PNG of the same capture beside
  the others', a replaced one beside its own previous PNG, and, for a port with a reference, beside
  the reference job's live capture.
- Coverage stays at 100% on `core`, and comes from `mods/coverage/` alone: cover a host function
  with a grug test there first, then a Java test, and `@GrugGenerated` only as a last resort.
  The gate counts only the unit tests, each game run's boot and `mods/coverage/`'s tests, so
  another mod's tests cannot be what reaches it; a
  class initializer counts wherever it ran, since it runs once per JVM. A test that
  hits a branch only when its timing happens to fall right (a poll landing while the client is
  behind the server) does not cover it, however many runs passed: the gate flakes. Make the hit
  deterministic first, by moving the decision into a pure function of the values the loader reads
  and unit-testing every combination (`GrugRenderSettle.lightSettled`); only if no test can force
  it, `@GrugGenerated` with a reason that says so.
  "A grug test cannot reach this" is not "no test can reach this".
- A coverage failure prints only the counts: `gh run download <run> --name coverage-report`, then
  look in each runner's XML for a `<line>` with `mi` or `mb` above 0. The report sums every runner,
  so a branch missed in one loader's adapter fails the gate even when another loader covers it.

## Writing

- No em-dashes in files, comments, commit messages or responses, except in quoted source text.
- GitHub prose (issues, pull requests, comments, commit messages) is never hard-wrapped: one line
  per paragraph or bullet. Repository files wrap at about 100 columns.
- Never repeat the title as the first line of an issue or pull request body.
- Commit messages state what changed and why in full sentences.
- A commit uses the repository's configured identity (`git config user.name` and `user.email`), never a
  synthetic one. GitHub counts a commit whose author it cannot link to an account as an unattributed
  change, and the `main` ruleset then requires an extra approval, which a rebase merge cannot give
  itself.
- Do not add repository documentation beyond this file.

## Errors are the only severity

grug has two outcomes, ok and err. `LOGGER.warn`, and a `LOGGER.error` that logs and carries on,
are a third severity: do not use them. Decide which of the two a warning, deprecation or soft
failure really is. `LOGGER.info` and `LOGGER.debug` are diagnostics, never a defect report.

- **An invariant throws** `Grug.fatal(...)`, which crashes the game on purpose even inside a script
  call, because the JNI layer would otherwise swallow the exception. Catching and carrying on past
  an invariant is the bug.
- **A bounded defect is reported and still fails its scope**: `TestTickContext.assert` uses
  `Grug.hostFunctionErrorHappened`, and a test file outside `tests/` fails the run, while the game
  keeps running.
- **A grug mod err is always contained**: the JNI layer prints and clears it and the script carries
  on. That is the sandbox, not a bug.
- Ok is silent, and "it works but the author should know" is not an option.

## Where things live

| path | what |
| :--- | :--- |
| `core/` | shared runtime: host functions, the test runner, `GrugRunWindow`, `GrugScreenshots` |
| `mod_api.json` | the host API mods may call |
| `mod_api.md` | generated names-only overview of `mod_api.json`: read it before writing grug or adding a host function, never edit it by hand |
| `mods/<mod>/code/*.grug` | the mod: `X-Block.grug`, `X_entity-BlockEntity.grug`, `X-Item.grug` |
| `mods/<mod>/tests/*.grug` | tests: `X-Test.grug`; one outside `tests/` is an err that fails the run |
| `mods/<mod>/about.json` | metadata, including the recreation fields on the first `derived_from` entry, and the `loaders` set a port that supports only some loaders declares (absent means every loader) |
| `mods/<mod>/screenshots/` | golden references: a directory at any depth, `screenshots/` itself included, holds either only subdirectories or only PNGs named after the loader that produced them (`GrugScreenshots.validateReferenceTrees`) |
| `loaders/<loader>/` | one per Minecraft version and mod loader |
| `test-saves/<name>.zip`, `loaders/<loader>/test-save.txt` | the world a loader's tests start from |
| `recreation.py`, `about_schema.py`, `dead_links.py` | metadata validation, each with its own tests |
| `.github/smoketest/` | the local logic smoketest (#1548): a C host on grug-rs that runs a mod's logic tests in about a second, without the game |

- The smoketest is a hint for porting agents rather than a verdict on a mod's behaviour: the real
  loader stays the oracle and the only source of goldens, and a green smoketest means only that the
  tests we wrote pass. Its one gate is the contract below. It covers logic and stubs every graphics
  call. A behaviour enters it only when a committed test asserts it and the real loader passes that
  test, and `mod_api.json` is its contract (`smoketest --contract` lists the entries it lacks). A new
  `mod_api.json` entry lands with its implementation in `.github/smoketest/src/`, or, when the call
  draws or
  measures a frame the host cannot observe, with a `graphics` line in `contract_baseline.txt` saying
  why: the smoketest job runs on any pull request that touches `mod_api.json`, and a missing entry
  with neither fails `pr gate`. A pull request that touches a mod runs that mod's logic tests in the
  same job too, as a report that never fails it, so a stale host shows up as counts in the log rather
  than staying green. Its hand-written
  code is in `src/`: one `.c` file per topic, joined by `host.h`, with generated code beside
  the Makefile; a new entry goes in the file and section of its topic.
  Its coverage (lines and branches, 100%
  eventually) comes from `mods/coverage/` tests alone; C tests of pure helpers go in a separate
  `selftest` binary that never feeds it, with expected values from a real JDK where a number is
  checked. A marker that hides a line or an arm from that gate carries `@YYYY-MM-DDTHH:MMZ`, the UTC
  minute a person or agent last checked its reason against the line and the tests, and a change to
  the fenced line, or to a test that reaches it, needs that check again: the stamp moves to the
  check's minute, or the marker goes and a test takes the arm. A branch that adds or moves a marker
  is measured on the `main` it will land on, with the markers neutralized for the measurement,
  because a reason true at an older commit can be false the moment it lands. Once it can run a
  mod's logic tests
  (#1586), run them there before a port's first push instead of using CI to find out whether the
  mod's shape works. Build the host at `-O0` while iterating (`make -j8 -C .github/smoketest
  OUT=/tmp/sm CFLAGS="-O0 -g -Wall -Wextra -Wpedantic -Werror -std=gnu11"`): after an edit to one
  `.c` file it rebuilds in about half a second (`host.h` rebuilds all), and a test run costs the same
  at any level because its time is inside the prebuilt `libgruggers.a`; `-O2` stays where a sanitizer
  build needs it.

- Add to `mod_api.json` whenever grug code would otherwise need a workaround. grug code stays
  plain and the API grows, so a hack in a `.grug` file is a defect and the missing
  host function is the fix. Hacks look like a table of constants standing in for a missing function
  (the cosine and sine of one segment's angle because grug has no trigonometry), a helper that
  rebuilds by hand what the host could give (a number drawn one digit at a time because there was no
  number to text), unrolled repetition, or a loop that approximates a value the game already
  computes. Read `mod_api.md` first, and when the function is missing add it in the same pull
  request as the mod that needs it, with `String.from_number` as the model of a small, general
  entry: general over what one mod happens to want, tested in `mods/coverage/` (including odd
  inputs), and justified in the pull request description, one entry at a time.
  Removals, replacements, test-only helpers and tooling fixes need no more than that.
- The goal is to port every Java mod to grug for every Minecraft version ever released, starting
  from Alpha 1.1.2_01, and for every mod loader ever released, so design an entry for the ports
  known to need it, not only the one at hand; one that no committed mod's code calls yet goes in an
  issue instead. Porting is therefore most of the work and most pull requests will change only `mods/`, so
  a saving counts for each pull request it will affect and is not discounted by how few have that
  shape today.
- An API addition lands with the port feature that needs it, not with a test alone. The caller is
  code the mod runs in the game, under its `code/` directory: a test file is not a caller, even when
  the game run executes it and even when it sits in the mod's own `tests/`, because otherwise any
  mod could justify an entry by testing it. A port that has no runtime code yet lands no host
  entries either; entries land with the stage that gives them a caller. A host entry that exists for
  tests themselves, such as a `TestTickContext` method or a `Screenshot` call, is the exception and
  lands with the test that needs it. `mods/coverage/` proves what the language and API accept, but
  it is not a caller: a new entry, or a change to one, comes with the grug mod code and test that
  use it (a new ported `mods/mekanism/` machine, say), and the coverage test is the second proof
  rather than the reason.
- A host class or grug entity type that exists only to carry one mod's own logic is never added:
  the file at the scope that would create it carries that logic itself, and only its state goes into
  host storage. An economy is rows in the mod-scoped store, with the code that reads them in the
  file that owns their scope, not an `Economy` grug entity that a server entity spawns. An entry
  exists when the host must own or version a concept for every mod, as `Config` does; the root file
  `code/main-Server.grug` and the store are the two such entries #1836 settles, and the mods
  planned for porting, which are the ports to design an entry for, are listed in #1212.
- Compare every new or changed `mod_api.json` entry with its Forge and Fabric equivalents, and say
  in the pull request how it compares. They are a reference, not a design to copy.
- A host function added for a port is free of the reference's bugs: `mod_api.json` serves every mod.
  The port reproduces such a bug in its own grug code where it can, else records a deviation.
- Nothing outside this repository uses the API yet, so delete a host function outright rather than
  deprecating it, and keep no changelog.
- `mods/coverage/` is the reference for what the language and API accept; read it before
  inventing syntax.
- A port's tests are about the port: whether it behaves and looks like its reference. A test of a
  host function, a loader or the runner goes in `mods/coverage/` even when it needs a block with a
  GUI and adds no coverage, using that mod's blocks and giving them what the test needs.

## Versions are pinned

Every version is exact and bumped by hand, when there is a reason to; bumping grug-rs
(`grugRsRevision` in `core/build.gradle.kts`) changes VM behaviour. The root Gradle wrapper is
pinned at 8.14 (SpongePowered Mixin and ForgeGradle 6 do not support Gradle 9). Pin locations and
bump commands are in #369. `core/`'s main sources compile with `--release 8`, so no `Set.of`,
`List.of` or `String.isBlank` there (the tests may use them).

A new control-wire call takes the next code and raises `networkProtocolVersion` past the number every
open pull request has taken, because two calls that pick the same pair silently mean different things
on two builds (#1040; #1449 and #1452 took 21 and 9 together on 2026-11-20, so #1452 moved to 22 and
10 before either merged).

## grug language rules that cost runs

- [grug-tests](https://github.com/grug-lang/grug-tests) is grug's spec. Its
  [grammar](https://raw.githubusercontent.com/grug-lang/grug-tests/refs/heads/main/grug_grammar.lark)
  lists every operator and construct (there is no `%`; `Math.remainder` is in `mod_api.md`), and
  `tests/` settles edge cases: `ok`, `err`, `err_runtime`, `err_spaces`, `mod_api_schema` and
  `mod_api_semantics`; ignore `wip`. The
  [grug README](https://raw.githubusercontent.com/grug-lang/grug/refs/heads/main/README.md) is the
  overview. Fetch raw URLs.
- A call's arguments must stay on one line.
- Variables are declared at member scope. Helpers are `local` functions defined after their first
  call.
- Names are lowercase. There are no member-scope `local` constants, and `+` does not join strings.
- Resource and entity strings cannot be passed to or returned from helpers; inline the call.
- `==` on an `Item` compares grug entity IDs; use `equals(a, b)`.
- On Alpha, `item("minecraft:cobblestone")` resolves to the block, so `set_item_in_slot` crashes.
  Prefer names that resolve to items everywhere.
- `unwrap()` on an empty `Option` is a runtime error; probe with `.has()`. Host function errors
  carry a grug source position, so read it before guessing.
- A `while` or `if` condition is evaluated every time it is reached, so a host function or helper
  call in one runs again on every iteration or every record. Hoist a value that cannot change into
  a local variable.

## Multiplayer authoring

The goal is that several mod authors write a new mod from scratch together on one multiplayer
server, never leaving it: they write the mod's server-side and client-side code, and its server-side
and client-side tests, and run those tests on that server. So multiplayer testing is not only a CI
job (#36): whatever carries a test between server and client (#1040) ships in the mod and works on
a live server, not compiled out of release jars. Starting a run (the hotkey, later a menu button)
is the operator's consent, so there is no prompt; a client obeys the server's screenshot, click and
screen calls only while a run that this player started is active, so an ordinary server cannot
drive a client that joined it. While a call waits for the client's answer the run may freeze the
world for every player. The intended use is a button in a menu: a server operator clicks it
to run one test of a mod, or all of a mod's tests, and the test room is built around that player's
current position, as the T key already does in singleplayer. A fake player (a bot, or a joined test
client) doing the graphics tests, so the operator's own camera is not taken over, is a long-term
nice-to-have, not a plan: bot support may be very hard to add to every loader, so until then the
clicking player's own client does the client-side work, and nothing is designed around a bot. grug
code may say which side a test runs on; hiding the distinction from test authors is not a goal (the
maintainer relaxed that in #1040), but tests that mix world changes with screenshots must keep
working. Mod authors never build packets: the channel is loader plumbing that the host functions
use.

CI exercises the client and server split on every loader whose suite runs. The `multiplayer` job
(`.github/scripts/run-multiplayer.sh`) starts the loader's dedicated server, which drives the
suite from its tick, and a client joins it through quick play, so a regression in the split fails
the build. A client-only call is forwarded to the joined client of the player who started the
run, `GUI.open` included. Every loader has such a leg (`.github/scripts/dedicated-needed.py`
lists all seven, though 1.7.10-forge's and 1.12.2-forge's run one test with no joined client),
which is what #36 closed on. The per-loader table that stood here, with 1.20.6 and the GUI calls
marked unsupported, had gone stale, so it is gone: which loader does what is stated in the issue
that changes it.

## Writing tests

- **R** in any world runs every test, in a normal build with no environment variable set, from
  source or an installed release, and the game stays open afterwards. A run forces 1280x720 and
  restores the previous resolution, so captures match the resolution their references were taken
  at. A failing test stops the run there and reports why in chat. On 1.20.6 and 1.2.5 Forge a run
  starts only for an operator and a non-operator is told so; the older loaders have no such check.
- **M** toggles the window between its size and a forced 1280x720 and prints the cursor's pixel
  position in chat, in the top-left-origin convention `TestTickContext.screenshot().equals` takes.
  Open the screen a test is being written against, press M, hover the pixel and read the `Cursor:`
  line: the coordinates M prints are the ones CI sees.
- `tick(ctx)` runs once per tick; `ctx.not_done()` keeps the test alive.
- Every call that drives or reads the running test is a method of `ctx` (`ctx.screenshot()`,
  `ctx.get_origin()`), so a helper that makes one takes `ctx` as a parameter. What describes the
  loader or the harness is a method of the test itself (`me.is_reference()`, `me.loader_name()`).
- The runner clears the test area before every test, so a test never compensates for an earlier one:
  it does not reset state a previous test left, close its screen, or guard against a leak. A test
  that opens a GUI is the one that closes it.
- A loader must name the level in its test save exactly, or the game generates a new random world.
- Block ids are handed out in name order, so a new block can move another's id. `high_block_id`
  depends on `zz_coverage_high_id` being last: name a new block in `mods/coverage/` to sort before
  it.
- Wait for a condition rather than a fixed tick count. A fixed count is right only when the thing
  waited for is itself a duration, such as an item travelling along a pipe. A GUI opening, a chunk
  arriving or a world settling has a condition, so wait on it even when it is awkward to name.
- The runner runs every test on the game's clock at the loader's maximum speed (#677): up to 10
  ticks pass in one frame, and a tick budget (200, or `set_max_ticks`) is multiplied by the speed.
  So a test never waits a tick count for something drawn or sent (a frame, a packet, the camera):
  wait for its condition. `GRUG_CI_MAX_GAME_SPEED=1` puts every test back at real time.
- `tolerance()` is a last resort for a rendering difference that cannot be fixed, never for a flaky
  capture. Each call needs a comment linking its tracking issue.
- Every response class in `mod_api.json` (a class the host passes to an export so it can answer,
  such as `ExtractResponse`) needs four tests in `mods/coverage/`, one per rule of `GrugResponse`:
  using the response after the export returned, answering twice with different answers, answering
  twice with the same answer, and returning without an answer. The base class enforces the rules
  once, so each class's tests prove it is wired to it.
- A fix for a defect that a failing or flaky run found ships with a test that fails without it, in
  the same pull request; passing runs afterwards are not evidence for a defect that failed one run
  in three. Prefer a grug test in `mods/coverage/`: it runs on every loader, whereas a Java test
  only reaches `core`. Loaders copy one another's adapter code, so a fix is not finished until every
  other loader's decompiled code has been read for the same defect, fixed in the same pull request,
  with the loaders found clean named. If the failure is intermittent, repeat the trigger many times
  inside one test, putting back the state it needs each time, and show it failing on `main`.

## Ports and the reference

- A port reproduces its reference exactly, in behaviour and in graphics, reference bugs included;
  there is no lesser standard. It targets the first entry of `about.json`'s `derived_from`: its
  `artifacts` are the reference files, its `runtime` is where they run, and `deviations` lists every
  known gap still to be closed, each with a tracking issue. Removing the `deviations` key is the
  precondition for calling a port finished, not the claim itself (the schema refuses an empty list),
  and from then on `Screenshot.tolerance` refuses any percentage above 0 in its tests (BuildCraft's
  checklist is #75). Removing the key is a claim about the reference, not only about the list:
  `deviations` holds the gaps someone found, so it goes only once every feature the reference
  registers has been checked against the port, with the map's feature list worked through row by
  row. A port with an empty list and a reference feature nobody started is an unfinished port with
  an empty list, and no agent may report it as done on the strength of the list alone. The claim
  itself is the `done` key, whose only values are `"logic"`, meaning the behaviour is complete and
  audited while no accepted capture asserts what the mod renders, and `"all"`, meaning the same plus
  an accepted golden for every rendered feature on every loader it runs on, which a mod that renders
  nothing through its own code (examplemod draws its blocks through vanilla's model system)
  satisfies because it has nothing of its own to capture. Leaving the key out is how a mod says it
  is not finished, the schema refuses every other value, and a mod that lists a `deviations`
  entry on its first lineage entry cannot claim either one.
- **Porting a whole mod.** Two subagents, in this order, and the second waits for the first's file. The
  research subagent reads the reference only and writes the map to
  `~/agent-workspaces/<repo>-<mod>-map.md` (a reboot clears `/tmp`, so never there): every block,
  item, tile entity, entity, GUI, renderer, recipe and pipe material the reference actually
  registers, with the file and line that registers it, its metadata variants and its recipes; every
  class that is dead code with the proof and which kind of dead code it is; the port's current state
  beside each row; and the host functions each live feature needs, marked against `mod_api.json`. A
  class name is neither a feature nor a non-feature: the registration sites and the reference's own
  `addName` display names decide, which is what keeps a port from building what the reference never
  ships (2.2.14's `BlockDockingStation` is declared and never constructed, and `EntityMechanicalArm`
  is the quarry's arm). A package whose classes are all named from outside it is an extension API,
  not a port list: it exists for other Java mods to call, and a grug mod implements no Java
  interface, so its behaviour classes are ported and its interfaces are not, their questions
  answered by grug functions and the host calls that already exist. The issue for the port carries
  the map's counts and decisions and names the file, so the table itself has one home.
- **The porting subagent**, spawned only once the map file exists, ports an entire mod from this
  brief, filled in: `(Port <mod> <version> completely: read AGENTS.md and the map at <path>, and
  work in <worktree> on branch <branch> from origin/main; port only the map's live rows. Work in
  four phases. Phase one is the grug code, the mod_api.json entry and the smoketest
  implementation each new host function needs, and every logic test the mod can have, iterated at
  -O0 until the mod compiles and each test prints PASS or FAIL and none is STUBBED; a mod with
  nothing a logic test can observe (a client-only overlay with no world effect, say) has no logic
  test, and is proved by the smoketest compiling it and answering each entry it calls, with a
  scratch driver for that kept outside the tree. No Java, no loader and no mods/coverage/ test in
  phase one; pushing the branch costs no CI, so push it for backup, but open no pull request yet.
  Phase two is the Java host functions and the loader the reference itself ships (the map's runtime
  loader), built locally with run-loader.sh until that build is green, because it is the first
  point the port meets the host a player uses; then the mods/coverage/ tests, and the mod's logic
  tests passing there. Phase three is the same for every other loader the port supports: that
  loader's adapter implements the entries the mod calls, the mod loads and its logic tests pass
  there, and about.json's loaders set grows to cover them, with a reason recorded for any loader
  left out. Phase four is the capture tests and their goldens, one per loader the mod runs on,
  which wait until phase three's logic tests pass on all of them, because a golden that pins a
  shape the behaviour already gets wrong is worse than none; then one pull request whose body
  carries the inventory, and one CI run.)`
  The phases are what keep a whole-mod port off GitHub's CI until the end: only a pull request or a
  push to `main` starts a workflow, so a branch push is free, and nothing in phase one needs Java,
  because `mod_api.json` is what grug compiles against and the smoketest implements the entry in C,
  and a `STUBBED` line is a test the host skipped rather than one that passed. A host gap the port
  meets is a `mod_api.json` addition with the code and test that call it, not a reason to drop a
  feature or to work around it in grug.
- The one exception is precision: a reference's Java `float` becomes a grug `number`, a 64-bit
  double. Do not emulate float32 rounding, and derive tick counts from float64 arithmetic. A mod's
  configs are the defaults the reference ships with.
- A port gives an item or block a recipe only where the version it targets has one, and copies that
  recipe exactly, with the same pattern or ingredients, the same result count and no ingredient the
  reference does not use. An item or block with no recipe in that version is spawned in with
  `mods/jei/`, never given an invented recipe, and a collision with the game's own recipe is solved
  by gating the port's recipe to the versions that lack it, never by changing its ingredients.
- Read the reference before inventing a model. BuildCraft 2.2.14 is already decompiled at
  `~/agent-workspaces/buildcraft-2.2.14-src/src`, with the original class files and textures in
  `classes/`; do not decompile it again. The jars are in `~/.technic/modpacks/tekkit/mods/` and
  Vineflower is at
  `~/.gradle/caches/forge_gradle/maven_downloader/org/vineflower/vineflower/1.10.1/vineflower-1.10.1.jar`.
  1.2.5 is decompiled under `loaders/1.2.5-forge/mcp125`; for other versions, decompile the
  exact jar from the Gradle caches rather than trusting memory.
- The reference run is the `reference` CI job: `GRUG_REFERENCE=1`, a harness-only `GRUG_MODS_DIR`
  and `GRUG_REFERENCE_MODS_DIR` at the mods `recreation.py stage` staged. Develop a reference
  fixture there, on a throwaway branch, never by launching the game locally.
- `mods/<mod>/screenshots/` holds only the port's own accepted captures. A reference's screenshot is
  never committed there, whether as a `*_reference` golden or as evidence for a rendering choice:
  the reference job compares its live capture, and a rejected rendering is recorded as a measurement
  in the issue or the run's artifact, never as a PNG in the tree.
- Mods ship copies of vanilla textures on purpose (preservation, and the running version often lacks
  them). Do not flag them as a licensing problem; a report about them from Mojang or Microsoft goes
  to the maintainer, and an agent never closes it.
- A rendering difference between Minecraft versions is usually vanilla, not a port bug, such as
  Alpha's GUI captures sitting one pixel right. Check the vanilla code before "fixing" the port, and
  a difference that vanilla does not explain, such as a face one loader draws and another misses, is
  the port's to fix.
- Only the reference's `runtime` is a strict graphical reference. BuildCraft and most mods never
  shipped for Alpha or Beta, so outside GUI elements nothing there says how a port should render:
  choose what players and modders would prefer, keep it the same across loaders where you can, and
  say what you chose in the pull request.

## Issues and pull requests

- Write an issue or pull request body to a file and pass `--body-file`; never inline it in a shell
  string, where `\n` stays two literal characters and a backtick runs a command, and both have
  reached a description (#809, #822, #824, #835). The same goes for a long comment. A `Closes #n`
  inside backticks is not a closing keyword either: GitHub reads it as code, so the pull request
  merges and the issue stays open (#571).
- Create an issue before a pull request, then set its type (`Bug`, `Feature` or `Task`) and then
  its effort (`High`, `Medium` or `Low`), in that order (Effort shows only once a type is set):
  `gh api repos/grug-lang/grug-for-minecraft/issues/<n> -X PATCH -f type=Task`, then
  `gh api repos/grug-lang/grug-for-minecraft/issues/<n>/issue-field-values -X POST --input -` with
  `{"issue_field_values":[{"field_id":36963465,"value":"Medium"}]}`.
- Give every new issue at least one fitting label (`gh label list`), with `--label` on
  `gh issue create`. Never add `planned` or `maybe planned`: the repository owner decides those.
- Current state goes in the body, never in a comment: when work advances what an issue or a pull
  request says (progress, results, what is left, a changed design), rewrite that body, because it
  is what the next reader reads first and a comment is not found by anyone scanning the list.
- Run `git add -A && pre-commit run --all-files` twice before pushing: the first run may reformat
  and fail, the second must pass. It only sees tracked files, hence the `git add`.
