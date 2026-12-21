# ploop / Design guidelines

**v1.0 · Product design standard · December 2026**  
**Audience:** UX designers, product engineers, design and coding agents.  
**Status:** Proposed standing standard for the v0 redesign. This Markdown file is canonical; the PDF is its human-readable companion. `SKILL.md` explains how to apply it.

> Know how you're doing. Understand why. Make a better next decision.

## 01 / Product north star

ploop is an open-source, local-first wearable companion for the 2025 screenless Polar Loop (SDK: Loop Gen 2), on iOS and Android. It is not a clone of WHOOP's algorithms, a medical device, or a database viewer. Its value is making personal biometric data meaningful without hiding the evidence.

**The daily experience:** understand last night's sleep → understand readiness → adapt today's effort → prepare for tonight. A glance should answer how am I doing; a tap should answer why.

| Principle | Design implication |
|---|---|
| Insight first, evidence always | Lead with a meaningful assessment; place supporting values and comparisons immediately beside it. No generic wellness filler. |
| Three pillars, one story | Recovery, Sleep and Load must work together, not compete for attention. Distinguish morning readiness from accumulated exertion. |
| Personal context | Prefer a user's recent baseline, target or historical trend to generic population judgments. |
| Progressive disclosure | Status → evidence → trend → calculation. Keep formulas available without making them the interface. |
| Calm performance | Precise, reassuring, premium; no guilt, alarmism, celebratory noise or arbitrary gamification. |
| User-owned data | Core experience works without an account, cloud or AI. Data location, export, deletion and optional AI disclosure are understandable. |

**Design character:** quiet, athletic, technical but approachable. Use WHOOP as a reference for hierarchy, daily loops and progressive disclosure, not for copying its visual identity, scores or proprietary assets.

**What to eliminate:** the alpha's oversized decorative serif, dim and ambiguous colors, floating numbers, formula dumps, unlabeled charts, vague recommendation bar, and API-key form as a primary experience.

**Rule precedence:** MUST = release requirement; SHOULD = default unless a reason is documented; MAY = optional. Verified data and safety take precedence over visual polish. A design change does not authorize new sensors, new scoring logic or changed medical claims.

## 02 / Information architecture & daily flow

**Primary navigation:** Today · Trends · Settings. Use icon + visible label and a distinct selected state. Recovery, Sleep and Load are same-date drill-downs from Today; Coach and logging are contextual entries. Avoid a separate Insights tab that duplicates Today. Do not add tabs without a distinct, frequent user task.

| Surface | Primary question | Primary action |
|---|---|---|
| Today | How am I doing, and what now? | Inspect the most relevant insight |
| Recovery | Why is my readiness different? | Inspect contributing signals |
| Sleep | Did I sleep enough, and how well? | Review target and last night |
| Load | How much cardiovascular effort have I accumulated? | Review effort or activity |
| Trends | What is changing over time? | Select metric/date and inspect |
| Settings | How do I control my device and data? | Manage device, targets, privacy |

### Today screen: mandatory reading order

1. **Orientation:** selected date, return to Today, sample/sync status; device shortcut with battery if available. Use previous/next controls with clear accessibility labels.
2. **Three pillars:** Recovery score /100 with status; Sleep score /100 with duration; Load /10 with status. All are tappable and share a common date. Scores and supporting labels must not be confused with sleep-target completion.
3. **Daily outlook:** one headline, up to two evidence-led sentences, one proportional next action. Favor the most important trade-off over three separate summaries.
4. **Your signals:** two or three strongest available measurements with units and baseline comparison; expand for more.
5. **My day / sleep plan:** actual events, contextual log action, editable sleep target. Display target-load bands or bedtime estimates only when supported and clearly labeled.

### Key journeys

- **Morning:** Today → outlook → Recovery or Sleep → evidence → return to Today.
- **During the day:** Today → Load → effort evidence → contextual activity log (if supported).
- **Evening:** Today → Sleep target → review duration/regularity → optional plan.
- **History:** Trends → select period and metric → select day → that day's details. Past days show completed activity, retrospective wording and Return to Today; never future advice.
- **First use:** explain local storage → pair supported Loop → sync → show available readings → explain baseline-building. Sample preview is optional and visibly labeled.

## 03 / Insight system

**Contract: observation → comparison → interpretation → action.** Every insight MUST reference its actual input data and preserve uncertainty. The strongest insight is the one that changes understanding or a decision, not the one with the most metrics.

| Layer | Example from 4 Dec alpha sample |
|---|---|
| Headline | Recovered, but ease off. |
| Observation + comparison | Recovery 80/100. HRV 79 ms (+5% vs recent baseline), resting HR 50 bpm (−4%). |
| Interpretation | Recovery is strong, but sleep was 46 min below the 8h target and load is already high at 6.7/10. |
| Action | Consider lighter activity for the rest of the day. |
| Evidence link | Why this insight? → relevant same-date metric details and sources. |

The action above is illustrative conservative guidance, not a validated training prescription. Use current date, actual load and supported inputs. Do not infer a cause merely because two measurements changed together. Do not treat favorable HRV as proof that strenuous activity is safe.

### Deterministic insight implementation

- Build insights from a structured payload: `id`, `date`, `metric_refs`, `values`, `units`, `comparison`, `baseline_window`, `data_quality`, `interpretation`, `action`, `source`, `rule_version`. This is a proposed UI contract, not a mandated database schema.
- Rank supported observations by relevance, reliability and usefulness. Resolve conflicting pillars in one narrative rather than issuing contradictory advice. Only one primary recommendation; supporting observations can be separate.
- If evidence is incomplete, state exactly what is missing and omit unsupported guidance. Do not fabricate ranges, trends, certainty, scores or causal explanations.
- Local deterministic templates MUST produce the same essential experience when AI is off. Optional BYOK Coach may elaborate on supplied facts, but cannot override the calculation engine, invent evidence or become the only path to an insight.

### Voice & microcopy

| Avoid | Prefer |
|---|---|
| Usable baseline. Open the score to see terms. | Your recovery is strong. See what's contributing. |
| Rest 92% | Sleep score 92/100 · 7h 14m of 8h target |
| Temperature lower (as a verdict) | Skin temperature −0.2 °C vs usual; explain any score effect separately. |
| Max HR 190, TRIMP male coefficient (in hero) | Load based on estimated settings. Review assumptions. |
| Optimize your wellness! | You slept 46 min less than your target. |

Use sentence case, plain English, direct numbers and specific units. Prefer “may”, “consider”, “vs your usual” where appropriate. Do not diagnose, shame, hype, or promise outcomes. Methodological caveats belong at the relevant metric, with further details behind a link.

## 04 / Visual system & color semantics

**Dark-first, not dark-only.** Use neutral surfaces and restrained color. Identity colors tell users which metric they are viewing; status colors tell users how to interpret a defined state. Never use amber for all Recovery scores or coral for every Load value.

| Semantic token | Dark | Light | Role |
|---|---|---|---|
| `canvas` | `#101618` | `#F4F7F6` | App background |
| `surface` | `#1B2427` | `#FFFFFF` | Cards / sheet |
| `text` | `#F1F5F4` | `#172124` | Primary type |
| `muted` | `#B4C1C5` | `#52636A` | Supporting type |
| `border` | `#65777C` | `#78898D` | Meaningful control outline |
| `sleep` | `#98B8FF` | `#315FA8` | Sleep identity |
| `load` | `#69D6E8` | `#006B7B` | Load identity |
| `positive` | `#7DE2B5` | `#146B46` | Defined favorable state |
| `caution` | `#F4C76C` | `#865900` | Defined intermediate state |
| `concern` | `#FF9F96` | `#A33232` | Defined concern state |

Recovery identity is neutral; a status chip or ring segment can reflect strong / moderate / low when those bands are defined. Sleep blue and Load cyan remain identity hues at all values; pair with distinct text/status indicators. High load is not intrinsically bad. Missing/unknown uses neutral text, never a warning by default. Use tokens rather than hard-coded colors. Define separate accessible fills if needed; don't assume an accent is valid as text on every surface.

### Typography, geometry & interaction

| Element | Default |
|---|---|
| Typeface | Inter or native system sans; regular / medium / semibold; tabular numerals |
| Headline score | 32–40 sp (Android) / equivalent scaled pt (iOS), semibold |
| Page title / section | 20–24 / 16–18 sp; sentence case |
| Body / label | 14–16 / 12–13 sp; body line height ~1.45× |
| Layout | 8-point rhythm (4 for fine alignment); 16–20 screen gutter; 12–16 radius |
| Interaction | Min 44 pt iOS / 48 dp Android tap area; clear focus/pressed/disabled states |

MUST meet WCAG AA contrast for ordinary text (4.5:1) and meaningful non-text controls/graphics (3:1), with large-text exceptions only where applicable. Check combinations in both themes. Support dynamic type, screen readers, reduced motion and safe areas. Let rows wrap; avoid clipped values. Use icons with labels, never ambiguous symbols alone. No decorative gradients, excessive shadows, oversized greetings, or cards around every line. Reserve generous space for comprehension, not empty spectacle.

## 05 / Components & data visualization

Use one coherent component library for both platforms, with native interaction conventions. Components SHOULD accept semantic tokens, content and explicit state rather than screen-specific styling.

| Component | Required anatomy / behavior |
|---|---|
| Pillar tile | Metric name, score + denominator, supporting value/status; tap opens same-date detail. Optional simple ring; no unlabeled gauge. |
| Insight panel | Short headline, evidence text, one action or drill-down; visible date/source context if needed. |
| Metric row | Name, value + unit, baseline delta or range, direction in text; tap to inspect source and history. |
| Trend chart | Metric title, period, units, labeled axes, personal reference when available, accessible summary and data-point selection. |
| Progress / range | Current value, labeled target or bounds, scale and marker; differentiate target from actual. No unsupported range. |
| Timeline | Local time, event label, source; completed vs planned distinction; explicit log action. |
| Method sheet | Inputs, units, source, assumptions, baseline, formula, version, coverage and missing-data policy. |
| State banner | Neutral status, what happened, last known time, specific next action when possible. |

### Chart selection rules

- **Scores / longitudinal metrics:** line chart with date ticks, meaningful fixed scale for bounded scores, labeled values and visible gaps. For HRV/RHR, use units and personal range with disclosed lookback; avoid truncated scale that exaggerates a change.
- **Sleep target:** horizontal progress bar with actual duration, target and difference. Use a separate composite score; 7h 14m / 8h is about 90% of target, not the composite 92/100.
- **Sleep stages:** hypnogram with labeled stage rows and clock-time axis, gaps and legend; optional stage-duration bars with totals. Do not plot suspect or unavailable mappings as validated stages.
- **Cardiovascular load:** cumulative line only if timestamped load exists; HR timeline or time-in-zone bars only with sufficient HR coverage and zone definitions. Daily summary is valid without inventing a timeline.
- **Data gaps:** break lines for missing observations; distinguish partial data, estimates and sample data; no fabricated interpolation or zero imputation. Show date, unit, source and coverage in the chart or adjacent disclosure.

Avoid dual axes, pie charts with tiny slices, decorative sparklines that hide units, and visually identical controls with different actions. Screen-reader summaries should describe the trend and offer a tabular alternative. A chart must answer a named question, not merely fill space.

## 06 / Metric detail & secondary screens

All metric details MUST use the same structure: **hero → interpretation → drivers → trend → how calculated**. The first viewport is useful without scrolling; methodology is a deliberate drill-down, not a permanent wall of math.

### Recovery

Hero: score /100, defined status, top evidence. Driver rows: HRV, resting HR, sleep and skin-temperature inputs where available; personal comparison and contribution must be distinguishable. “Usual” temperature can still affect an algorithm, so explain the distinction. Show baseline period, completeness, model version and assumptions under methodology. Do not claim a WHOOP-equivalent score.

### Sleep

Hero: actual sleep duration, target/shortfall, composite score separately. Evidence: efficiency, regularity, bedtime/wake and available stage totals; chart only when validated. Keep target editable and explain any recommended time in bed. Label Polar-derived stages and device estimates. Do not imply medical sleep staging accuracy.

### Load

Hero: cumulative cardiovascular load /10, current-day status. Evidence: TRIMP (when HR-based), active time, steps, device-estimated active/BMR calories as distinct metrics. Expose estimated max HR (alpha default 190 bpm) and coefficient choice; if no HR, label step/calorie fallback as an estimate, not TRIMP. No muscular-load claims or invented zones. Do not silently change formula, weights or thresholds.

### Trends, Settings and Coach

**Trends:** metric selector, 7/30/90-day period, latest vs period comparison, labeled chart, optional table, day drill-down. Do not mix unlike units on an unexplained line.

**Settings:** group Device & sync, Personal targets, Data & privacy, Appearance, Advanced / AI. Use purposeful defaults and inline validation. Export/import and deletion controls must be understandable; confirm destructive actions and clearly state scope. Google Drive is planned, not active in v0. Sample data belongs in a clearly marked demo control.

**Coach:** contextual optional feature, not mandatory primary navigation. Keep key setup in Settings, explain which data is sent to the chosen provider before sending, and never expose keys in screenshots/logs. Core scores and insights remain local and functional without AI.

## 07 / Trust, states & data integrity

| State | Required presentation |
|---|---|
| Loading / syncing | Skeleton or progress with status; preserve last valid readings as dated, not fresh. |
| Empty / first use | Explain next step (pair, sync or wear overnight); no zero scores. |
| Baseline building | Say what is available and what is not; explain more nights are needed without inventing a threshold. |
| Partial / estimated | Mark affected metric and missing inputs, source, coverage and estimate assumptions. |
| Stale / disconnected | Show last successful sync and an actionable reconnect/sync path; no silent stale data. |
| Sample | Persistent, prominent sample label on every surface; never treat synthetic values as real. |
| Error / unsupported | Specific, non-blaming explanation; retry or safe alternative. Hide unsupported controls, not evidence. |
| Historical | Selected local date, completed values, no present-tense recommendation; return to Today. |

### Data contract and P0 engineering checks

A measurement shown in UI needs a unit, time/date, source (Polar vs derived vs estimate), availability and context. Score provenance must include algorithm version, inputs and assumptions. Derived summaries must use the same selected date/timezone as their details. Display precision should reflect measurement quality; never invent accuracy. A user can inspect and export their data regardless of whether AI is configured.

From the alpha audit (sample data, not a diagnosis):

- Sleep-stage mapping: 352 min REM of 434 min asleep (~81%) is unusual. Verify fixture realism, timestamps, stage mapping and totals before trusting the chart. Flag unresolved stage data rather than silently fixing it.
- Sleep target: Rest 92 is a weighted composite, not 92% of sleep need. 7h 14m of 8h is ~90%. Name and display both independently.
- Load: distinguish HR-based TRIMP from the step/calorie fallback; expose default max HR and coefficient assumptions. Do not invent a target range or equate high load with danger.
- Recovery: show baseline length and completeness; verify temperature direction vs magnitude and score contribution. No claims that favorable signs guarantee readiness.

**Privacy:** local storage is v0. Export, local deletion and optional AI controls should be discoverable. Planned sync must not look enabled. Do not upload data or add telemetry, mandatory accounts or remote dependencies by default. Disclose any external transmission, its purpose and user control. Keep core behavior independent of external AI.

## 08 / Delivery & agent review standard

### Design deliverables

P0: shared tokens, component variants, Today, Recovery, Sleep, Load, Trends, date navigation and grouped Settings. Prototype morning check-in and past-day drill-down. P1: pairing/sync, export/delete, activity logging and optional Coach. Include dark/light, small screen, large text and every applicable state from section 07.

**Before implementing:** inspect current components, data models, existing tokens and real available inputs. Reuse or refactor shared components; don't create a parallel visual system. If the requested change needs unsupported data, mark the dependency and design an honest fallback. Do not change scoring logic unless explicitly requested and separately reviewed.

**Before handoff:** attach relevant before/after screenshots or Figma frames, state coverage, data mapping and known blockers. Explain deviations from this guide. If rendering/testing is not available, say so; never report unrun tests as passed.

### Release checklist

- [ ] Within 5–10 seconds, a user can identify readiness, the most important evidence and a sensible next action. Test with five users before visual polish; record actual results.
- [ ] One tap from pillar to evidence; at most two taps from pillar to method. Same date and units across Today, details and trends.
- [ ] Every insight is evidence-backed; no invented claims, unexplained scores or unsupported suggestions. Contradictory signals are acknowledged.
- [ ] Each chart has a purpose, labels, units, date range, accessible summary and honest gaps. No unlabeled or unsupported ranges.
- [ ] Semantic tokens, typography, spacing, contrast, touch targets, dynamic type and both themes are checked. Color is never the only signal.
- [ ] Empty, loading, stale, disconnected, partial, estimated, sample and baseline-building states are represented where applicable.
- [ ] Core experience works offline and without AI; privacy settings and export/delete remain discoverable. No new remote dependency without approval.
- [ ] No accidental change to metric computation, provenance or data retention. Data-quality blockers are reported separately from UI changes.

### Maintenance and references

Update this Markdown and regenerate its PDF together when product conventions change; keep `SKILL.md` concise and aligned. This standard derives from the ploop Alpha UX Audit & Redesign Brief (eight supplied screenshots, December 2026) and expands it with component contracts, light-theme tokens and agent acceptance rules. These are design proposals, not live-tested findings. WHOOP reference patterns: [Home](https://www.whoop.com/us/en/thelocker/the-all-new-whoop-home-screen/), [navigation](https://support.whoop.com/s/article/Navigating-the-WHOOP-Mobile-App?language=en_US), [Recovery](https://support.whoop.com/s/article/WHOOP-Recovery?language=en_US), [Sleep](https://support.whoop.com/s/article/WHOOP-Sleep?language=en_US), [Strain](https://support.whoop.com/s/article/WHOOP-Strain). No proprietary assets or scoring parity implied.
