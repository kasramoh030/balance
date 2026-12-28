#!/usr/bin/env python3
"""HabitGuard — delivery gate against superficial/formal task execution.

Encodes the lessons from real failures on this project:
  * official bank logos deleted and replaced with drawn glyphs instead of
    fixing their presentation (user rejected it);
  * animations declared "very smooth and beautiful" from prototype CSS
    numbers alone, without ever running the app;
  * CI-green / APK-built reported as if it proved quality.

A delivery may claim COMPLETE only when: official assets were not removed
without recorded user approval, every edited file was read first, every
criterion is measurable and passed, and every changed UI surface has real
visual evidence whose files exist. Build success alone never passes a
visual task.

Stdlib only. See AGENTS.md at the repo root for the full working rules.
"""
from __future__ import annotations

import pathlib
import tempfile
from dataclasses import dataclass, field

RULE_ASSET = "asset-removal"
RULE_READ = "read-before-edit"
RULE_CRITERIA = "measurable-criteria"
RULE_EVIDENCE = "visual-evidence"
RULE_PROTOTYPE = "prototype-comparison"
RULE_BUILD = "build-verification"

VISUAL_KINDS = {
    "screenshot", "video", "screen_recording", "screenshot_compare",
    "emulator_log", "device_log",
}
# Sources that do NOT count as verification, however they are labelled.
UNVERIFIED_SOURCES = {"", "none", "code_reading", "ci", "build", "assumption"}

VAGUE_TOKENS = (
    "very smooth", "beautiful", "smooth and beautiful", "perfectly",
    "exact match", "match exactly", "premium feel",
    "زیبا", "نرم و زیبا", "خیلی نرم", "عیناً", "دقیقاً مثل",
)

UI_MARKERS = (
    "/res/layout/", "/res/anim/", "/res/interpolator/", "/res/drawable/",
    "activity.java", "bottomnav", "sparkline", "expressiveui",
    "widget", "onboarding", "bankmark",
)


@dataclass
class Criterion:
    text: str = ""
    metric: str = ""          # measurable operationalization, e.g. "400ms cubic-bezier(0.2,0.8,0.2,1)"
    status: str = "unverified"  # pass | fail | unverified


@dataclass
class Evidence:
    kind: str = ""            # screenshot | video | screenshot_compare | emulator_log ...
    path: str = ""            # repo-relative path; the file must exist
    surface: str = ""         # must match an entry in surfaces_changed
    captured_from: str = ""   # emulator | device | browser | prototype_render ...
    notes: str = ""


@dataclass
class AssetRemoval:
    path: str = ""
    approved_by_user: bool = False
    reason: str = ""


@dataclass
class Manifest:
    task: str = ""
    surfaces_changed: list = field(default_factory=list)   # e.g. ["dashboard", "history"]
    files_read: list = field(default_factory=list)
    files_edited: list = field(default_factory=list)
    deleted_files: list = field(default_factory=list)
    criteria: list = field(default_factory=list)           # list[Criterion]
    evidence: list = field(default_factory=list)           # list[Evidence]
    asset_removals: list = field(default_factory=list)     # list[AssetRemoval]
    prototype_required: bool = False
    prototype_reference: str = ""
    build_pass: bool = False
    visual_checked: bool = False
    ui_change: object = None   # None -> infer from edited files / surfaces


@dataclass
class Finding:
    rule: str = ""
    message: str = ""


@dataclass
class GateResult:
    findings: list = field(default_factory=list)           # list[Finding] (errors only, for now)

    @property
    def ok(self) -> bool:
        return not self.findings

    @property
    def can_claim_complete(self) -> bool:
        return self.ok


def _norm(path) -> str:
    return str(path).replace("\\", "/")


def is_official_asset(path) -> bool:
    """Official bank/brand artwork whose removal needs explicit user approval."""
    n = _norm(path)
    name = pathlib.PurePosixPath(n).name
    return (
        name.startswith("bank_")
        or "ic_balance" in name
        or "ic_launcher" in name
        or "/mipmap" in n
        or name == "BankIcon.java"
    )


def infer_ui_change(m: Manifest) -> bool:
    if m.ui_change is not None:
        return bool(m.ui_change)
    if m.surfaces_changed:
        return True
    lowered = [_norm(f).lower() for f in m.files_edited]
    return any(marker in f for f in lowered for marker in UI_MARKERS)


def evaluate(m: Manifest, repo_root=None) -> GateResult:
    """Run all anti-superficial rules. Any finding blocks a COMPLETE claim."""
    findings: list[Finding] = []
    ui = infer_ui_change(m)
    root = pathlib.Path(repo_root) if repo_root else None

    # Rule 1 — official assets: no removal/replacement without recorded approval.
    declared = {_norm(a.path) for a in m.asset_removals}
    for a in m.asset_removals:
        if is_official_asset(a.path) and not a.approved_by_user:
            findings.append(Finding(RULE_ASSET,
                f"Official asset removed without recorded user approval: {a.path}. "
                "Fix its presentation (padding/clipping/background) instead of deleting it."))
    for d in m.deleted_files:
        if is_official_asset(d) and _norm(d) not in declared:
            findings.append(Finding(RULE_ASSET,
                f"Undeclared deletion of official asset: {d}. "
                "Declare it in asset_removals with approved_by_user, or restore it."))

    # Rule 2 — read before edit.
    read_set = {_norm(p) for p in m.files_read}
    unread = [p for p in m.files_edited if _norm(p) not in read_set]
    if unread:
        findings.append(Finding(RULE_READ,
            "Edited without being read first (list them in files_read): "
            + ", ".join(sorted(unread))))

    # Rule 3 — criteria exist, are measurable, and passed.
    if not m.criteria:
        findings.append(Finding(RULE_CRITERIA,
            "No acceptance criteria. Write measurable criteria in the manifest BEFORE coding."))
    for c in m.criteria:
        label = c.text or "(unnamed criterion)"
        lowered = c.text.lower()
        vague = any(tok in lowered for tok in VAGUE_TOKENS)
        if vague and not c.metric.strip():
            findings.append(Finding(RULE_CRITERIA,
                f"Vague criterion without a metric: '{label}'. Operationalize it "
                "(durations ms, curves, dp, fps, screenshot comparison) in the metric field."))
        if c.status != "pass":
            findings.append(Finding(RULE_CRITERIA,
                f"Criterion not passed (status={c.status}): '{label}'. "
                "Unverified or failed criteria cannot be reported as done."))

    # Rule 4 — build must actually have passed (necessary, never sufficient).
    if not m.build_pass:
        findings.append(Finding(RULE_BUILD,
            "build_pass is not true. A delivery with no successful build cannot claim completion."))

    # Rule 5 — visual evidence per changed surface for UI work.
    if ui:
        if not m.visual_checked:
            findings.append(Finding(RULE_EVIDENCE,
                "UI changed but visual_checked is false. Build/CI success is NOT visual "
                "verification; run the app or capture screenshots/video per surface."))
        for surface in m.surfaces_changed:
            evs = [e for e in m.evidence if e.surface == surface and e.kind in VISUAL_KINDS]
            if not evs:
                findings.append(Finding(RULE_EVIDENCE,
                    f"No visual evidence for surface '{surface}'. "
                    "Code reading does not count; capture a screenshot/video from emulator/device."))
            for e in evs:
                if e.captured_from.strip().lower() in UNVERIFIED_SOURCES:
                    findings.append(Finding(RULE_EVIDENCE,
                        f"Evidence for '{surface}' has unverified source "
                        f"(captured_from='{e.captured_from}'). Use emulator/device/browser capture."))
                if not e.path.strip():
                    findings.append(Finding(RULE_EVIDENCE,
                        f"Evidence for '{surface}' has no path."))
                elif root is not None:
                    p = pathlib.Path(e.path)
                    exists = p.exists() if p.is_absolute() else (root / p).exists()
                    if not exists:
                        findings.append(Finding(RULE_EVIDENCE,
                            f"Evidence file does not exist: {e.path} (surface '{surface}'). "
                            "Capture it for real; placeholder paths do not pass."))

    # Rule 6 — prototype fidelity needs source reference + render comparison.
    if m.prototype_required:
        if not m.prototype_reference.strip():
            findings.append(Finding(RULE_PROTOTYPE,
                "prototype_required is true but prototype_reference is empty. "
                "Point to the exact prototype source you inspected."))
        for surface in m.surfaces_changed:
            has_compare = any(e.surface == surface and e.kind == "screenshot_compare"
                              for e in m.evidence)
            if not has_compare:
                findings.append(Finding(RULE_PROTOTYPE,
                    f"No screenshot_compare evidence for surface '{surface}'. "
                    "Matching a prototype requires comparing renders, not just reading its code."))

    return GateResult(findings=findings)


def render_verdict(result: GateResult, m: Manifest) -> str:
    if result.ok:
        return (f"COMPLETE — '{m.task}': all criteria passed with evidence. "
                "(Build, visual, and criteria gates all green.)")
    lines = [f"BLOCKED — cannot claim completion for '{m.task}':"]
    for f in result.findings:
        lines.append(f"  [{f.rule}] {f.message}")
    lines.append("Fix the above (or report those items as UNVERIFIED) — do not soften BLOCKED into 'done'.")
    return "\n".join(lines)


def manifest_from_dict(d: dict) -> Manifest:
    def crit(c):
        return Criterion(text=c.get("text", ""), metric=c.get("metric", ""),
                         status=c.get("status", "unverified"))
    def ev(e):
        return Evidence(kind=e.get("kind", ""), path=e.get("path", ""),
                        surface=e.get("surface", ""), captured_from=e.get("captured_from", ""),
                        notes=e.get("notes", ""))
    def rem(a):
        return AssetRemoval(path=a.get("path", ""),
                            approved_by_user=bool(a.get("approved_by_user", False)),
                            reason=a.get("reason", ""))
    return Manifest(
        task=d.get("task", ""),
        surfaces_changed=list(d.get("surfaces_changed", [])),
        files_read=list(d.get("files_read", [])),
        files_edited=list(d.get("files_edited", [])),
        deleted_files=list(d.get("deleted_files", [])),
        criteria=[crit(c) for c in d.get("criteria", [])],
        evidence=[ev(e) for e in d.get("evidence", [])],
        asset_removals=[rem(a) for a in d.get("asset_removals", [])],
        prototype_required=bool(d.get("prototype_required", False)),
        prototype_reference=d.get("prototype_reference", ""),
        build_pass=bool(d.get("build_pass", False)),
        visual_checked=bool(d.get("visual_checked", False)),
        ui_change=d.get("ui_change", None),
    )


def template_manifest_dict() -> dict:
    """Starter manifest: intentionally incomplete, so the gate BLOCKS until
    real criteria, reads, and evidence are filled in. That is the point."""
    return {
        "_instructions": "Create this BEFORE coding. Fill criteria with metrics, "
                         "list files as you read them, capture real evidence files, "
                         "then run check_delivery.py. The gate blocks until every "
                         "criterion passes and evidence files exist.",
        "task": "describe the task in one line",
        "surfaces_changed": ["dashboard"],
        "files_read": [],
        "files_edited": [],
        "deleted_files": [],
        "criteria": [
            {"text": "example: entrance animation matches prototype curve",
             "metric": "400ms cubic-bezier(0.2,0.8,0.2,1), 12dp rise, screenshot_compare per surface",
             "status": "unverified"}
        ],
        "evidence": [],
        "asset_removals": [],
        "prototype_required": False,
        "prototype_reference": "",
        "build_pass": False,
        "visual_checked": False,
    }


def _bad_manifest() -> Manifest:
    """Reconstruction of the old superficial pattern: build green, logos gone,
    'very smooth and beautiful', no evidence."""
    return Manifest(
        task="make animations very smooth and beautiful, match prototype exactly",
        surfaces_changed=["dashboard"],
        files_read=[],
        files_edited=["MainActivity.java", "ExpressiveUi.java"],
        deleted_files=["app/src/main/res/drawable/bank_melli.xml"],
        criteria=[Criterion(text="animations are very smooth and beautiful", status="unverified")],
        evidence=[],
        prototype_required=True,
        prototype_reference="",
        build_pass=True,        # CI was green — and that was treated as 'done'
        visual_checked=False,
    )


def _good_manifest(evidence_rel_path: str) -> Manifest:
    return Manifest(
        task="retune dashboard entrance to prototype spec",
        surfaces_changed=["dashboard"],
        files_read=["MainActivity.java", "ExpressiveUi.java"],
        files_edited=["MainActivity.java", "ExpressiveUi.java"],
        deleted_files=[],
        criteria=[Criterion(
            text="dashboard cards rise 12dp and fade in on the prototype curve",
            metric="400ms cubic-bezier(0.2,0.8,0.2,1); screenshot_compare dashboard before/after",
            status="pass")],
        evidence=[Evidence(kind="screenshot_compare", path=evidence_rel_path,
                           surface="dashboard", captured_from="emulator")],
        prototype_required=True,
        prototype_reference="prototype/src/app/globals.css (.anim-rise)",
        build_pass=True,
        visual_checked=True,
    )


def self_test():
    """Returns (ok, lines): the bad pattern must BLOCK, the proper one must PASS."""
    lines = []
    bad = _bad_manifest()
    bad_result = evaluate(bad)
    lines.append("SELF-TEST bad pattern (CI green, logos deleted, vague claim, no evidence):")
    lines.append(render_verdict(bad_result, bad))
    expected_rules = {RULE_ASSET, RULE_READ, RULE_CRITERIA, RULE_EVIDENCE, RULE_PROTOTYPE}
    got_rules = {f.rule for f in bad_result.findings}
    bad_ok = expected_rules.issubset(got_rules)

    with tempfile.TemporaryDirectory() as tmp:
        ev_dir = pathlib.Path(tmp) / "evidence"
        ev_dir.mkdir()
        (ev_dir / "dashboard.png").write_bytes(b"fake-png-for-gate-test")
        good = _good_manifest("evidence/dashboard.png")
        good_result = evaluate(good, repo_root=pathlib.Path(tmp))
        lines.append("SELF-TEST proper pattern (read-first, measurable criteria, real evidence file):")
        lines.append(render_verdict(good_result, good))
        good_ok = good_result.ok

    lines.append(f"SELF-TEST RESULT: bad_blocked={bad_ok} good_passed={good_ok} "
                 f"-> {'PASS' if (bad_ok and good_ok) else 'FAIL'}")
    return (bad_ok and good_ok), lines
