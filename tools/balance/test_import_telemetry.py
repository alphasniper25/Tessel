import io
import json
import tempfile
import unittest
import zipfile
from pathlib import Path
from uuid import uuid4

from import_telemetry import import_journals, read_segment


class ImportTelemetryTest(unittest.TestCase):
    def records(self, *, role="solo", assisted=False):
        run, segment = str(uuid4()), str(uuid4())
        meta = dict(build=106, source="deadbeef", balance_checksum="abcd", ruleset="campaign-36",
                    role=role, assisted=assisted, difficulty="NORMAL", frame="TANK", gear=[], input_hz=5)
        events = [("start", meta), ("income", {"amount": 42}), ("stage_clear", {}),
                  ("end", {"outcome": "death", "dropped_events": 0})]
        rows = [dict(schema=1, run=run, segment=segment, seq=i, event=event, stage=1, tick=i, at_ms=i, data=data)
                for i, (event, data) in enumerate(events, 1)]
        return f"{run}_{segment}.jsonl", rows

    @staticmethod
    def encoded(rows):
        return "".join(json.dumps(row) + "\n" for row in rows).encode()

    def test_reads_raw_and_archive_deduplicates_and_calibrates(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder)
            name, rows = self.records()
            raw = out / name
            raw.write_bytes(self.encoded(rows))
            archive = out / "export.zip"
            with zipfile.ZipFile(archive, "w") as file:
                file.writestr(name, self.encoded(rows[:3]))
                guest_name, guest = self.records(role="client")
                file.writestr(guest_name, self.encoded(guest))
            report = import_journals([archive, raw], out)
            self.assertEqual(report["duplicate_records"], 3)
            self.assertEqual(report["calibration_rows"], 1)
            self.assertEqual(report["income"][0]["median"], 42)
            self.assertIn("NORMAL,1,42", (out / "income-profile.csv").read_text())

    def test_rejects_bad_schema_and_identity(self):
        name, rows = self.records()
        with self.assertRaisesRegex(ValueError, "identity"):
            read_segment(io.BytesIO(self.encoded(rows)), "another-name", name)
        rows[0]["schema"] = 2
        with self.assertRaisesRegex(ValueError, "schema"):
            read_segment(io.BytesIO(self.encoded(rows)), name, name)

    def test_without_consent_for_complete_campaign_calibration(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder)
            name, rows = self.records(assisted=True)
            file = out / name
            file.write_bytes(self.encoded(rows))
            self.assertEqual(import_journals([file], out)["calibration_rows"], 0)

    def test_rejects_archive_path(self):
        with tempfile.TemporaryDirectory() as folder:
            out = Path(folder)
            archive = out / "invalid.zip"
            with zipfile.ZipFile(archive, "w") as file:
                file.writestr("../out.jsonl", b"")
            with self.assertRaisesRegex(ValueError, "invalid journal entries"):
                import_journals([archive], out)
