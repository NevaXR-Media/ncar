import unittest
from release_metadata import release_metadata


class ReleaseMetadataTests(unittest.TestCase):
    def test_uses_checked_in_version(self):
        self.assertEqual({"version": "0.1.66"}, release_metadata(
            {"VERSION_MAJOR": "0", "VERSION_MINOR": "1", "VERSION_PATCH": "66"}))

    def test_rejects_nonversion_text(self):
        with self.assertRaises(ValueError):
            release_metadata({"VERSION_MAJOR": "0", "VERSION_MINOR": "1", "VERSION_PATCH": "66;echo"})

    def test_ncar_pins_a_real_foundation_version_and_page_size(self):
        values = {"VERSION_MAJOR": "0", "VERSION_MINOR": "1", "VERSION_PATCH": "0",
                  "NFOUNDATION_VERSION": "0.1.66", "NATIVE_PAGE_SIZE": "4096"}
        self.assertEqual("4096", release_metadata(values)["native_page_size"])
        values["NFOUNDATION_VERSION"] = "local"
        with self.assertRaises(ValueError):
            release_metadata(values)
