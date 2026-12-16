import argparse
import importlib.util
from pathlib import Path
import tempfile
import unittest

spec = importlib.util.spec_from_file_location("poc", Path(__file__).with_name("poc.py"))
poc = importlib.util.module_from_spec(spec)
spec.loader.exec_module(poc)


class ExperimentTests(unittest.TestCase):
    def test_catalog_validates_identity_and_preserves_attribution(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder, "input.tsv")
            output = Path(folder, "catalog.tsv")
            header = "\t".join(poc.TAXON_FIELDS) + "\n"
            row = "\t".join(("id", "Scientific name", "", "", "", "", "", "source", "license", "1")) + "\n"
            source.write_text(header + row)
            poc.catalog(argparse.Namespace(input=source, output=output))
            self.assertEqual("Scientific name", poc.read_taxa(output)[0]["scientific"])
            source.write_text(header + row + row)
            with self.assertRaises(ValueError):
                poc.read_taxa(source)

    def test_integrity_rejects_modified_files(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder, "file")
            path.write_bytes(b"test")
            sha = poc.digest(path)
            poc.verify(path, 4, sha)
            path.write_bytes(b"best")
            with self.assertRaises(ValueError):
                poc.verify(path, 4, sha)


if __name__ == "__main__":
    unittest.main()
