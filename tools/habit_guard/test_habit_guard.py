#!/usr/bin/env python3
"""Tests for HabitGuard: each test pins one anti-superficial rule to a past failure."""
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from habit_guard import (  # noqa: E402
    RULE_ASSET, RULE_CRITERIA, RULE_EVIDENCE, RULE_PROTOTYPE, RULE_READ,
    AssetRemoval, Criterion, Evidence, Manifest, evaluate, self_test,
)


def rules(result):
    return {f.rule for f in result.findings}


def proper_manifest(**overrides):
    m = Manifest(
        task="retune dashboard entrance",
        surfaces_changed=["dashboard"],
        files_read=["MainActivity.java"],
        files_edited=["MainActivity.java"],
        criteria=[Criterion(text="cards rise 12dp on prototype curve",
                            metric="400ms cubic-bezier(0.2,0.8,0.2,1)", status="pass")],
        evidence=[Evidence(kind="screenshot", path="evidence/dashboard.png",
                           surface="dashboard", captured_from="emulator")],
        build_pass=True,
        visual_checked=True,
    )
    for key, value in overrides.items():
        setattr(m, key, value)
    return m


class HabitGuardTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = pathlib.Path(self.tmp.name)
        ev = self.root / "evidence"
        ev.mkdir()
        (ev / "dashboard.png").write_bytes(b"png")

    def tearDown(self):
        self.tmp.cleanup()

    def test_proper_delivery_passes(self):
        self.assertTrue(evaluate(proper_manifest(), repo_root=self.root).ok)

    def test_ci_green_alone_blocks_visual_task(self):
        # The old pattern: build passed, nothing was ever looked at.
        m = proper_manifest(visual_checked=False, evidence=[])
        result = evaluate(m, repo_root=self.root)
        self.assertFalse(result.ok)
        self.assertIn(RULE_EVIDENCE, rules(result))

    def test_unapproved_official_logo_removal_blocks(self):
        m = proper_manifest(deleted_files=["app/src/main/res/drawable/bank_melli.xml"])
        self.assertIn(RULE_ASSET, rules(evaluate(m, repo_root=self.root)))

    def test_declared_unapproved_removal_blocks_but_approved_passes(self):
        bad = proper_manifest(asset_removals=[
            AssetRemoval(path="res/drawable/bank_melli.xml", approved_by_user=False)])
        self.assertIn(RULE_ASSET, rules(evaluate(bad, repo_root=self.root)))
        good = proper_manifest(asset_removals=[
            AssetRemoval(path="res/drawable/bank_melli.xml", approved_by_user=True,
                         reason="user explicitly approved in chat")])
        self.assertTrue(evaluate(good, repo_root=self.root).ok)

    def test_vague_criterion_without_metric_blocks(self):
        m = proper_manifest(criteria=[
            Criterion(text="animations are very smooth and beautiful", status="pass")])
        self.assertIn(RULE_CRITERIA, rules(evaluate(m, repo_root=self.root)))

    def test_unverified_criterion_blocks_even_if_build_passed(self):
        m = proper_manifest(criteria=[
            Criterion(text="cards rise 12dp", metric="400ms", status="unverified")])
        self.assertIn(RULE_CRITERIA, rules(evaluate(m, repo_root=self.root)))

    def test_edit_without_read_blocks(self):
        m = proper_manifest(files_edited=["MainActivity.java", "HistoryActivity.java"])
        self.assertIn(RULE_READ, rules(evaluate(m, repo_root=self.root)))

    def test_missing_evidence_file_blocks(self):
        m = proper_manifest(evidence=[Evidence(
            kind="screenshot", path="evidence/does-not-exist.png",
            surface="dashboard", captured_from="device")])
        self.assertIn(RULE_EVIDENCE, rules(evaluate(m, repo_root=self.root)))

    def test_code_reading_is_not_evidence(self):
        m = proper_manifest(evidence=[Evidence(
            kind="screenshot", path="evidence/dashboard.png",
            surface="dashboard", captured_from="code_reading")])
        self.assertIn(RULE_EVIDENCE, rules(evaluate(m, repo_root=self.root)))

    def test_prototype_task_requires_render_comparison(self):
        m = proper_manifest(prototype_required=True,
                            prototype_reference="prototype/globals.css")
        # screenshot alone is not a comparison
        self.assertIn(RULE_PROTOTYPE, rules(evaluate(m, repo_root=self.root)))
        m.evidence = [Evidence(kind="screenshot_compare", path="evidence/dashboard.png",
                               surface="dashboard", captured_from="emulator")]
        self.assertTrue(evaluate(m, repo_root=self.root).ok)

    def test_self_test(self):
        ok, _lines = self_test()
        self.assertTrue(ok)


if __name__ == "__main__":
    unittest.main(verbosity=2)
