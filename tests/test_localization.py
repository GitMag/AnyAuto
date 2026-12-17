"""Validate the app's translations without an Android SDK or connected device."""

from pathlib import Path
import re
import unittest
import xml.etree.ElementTree as ET


RES = Path(__file__).resolve().parents[1] / "res"
PLACEHOLDER = re.compile(r"%\d+\$[sd]")


def resources(folder):
    root = ET.parse(RES / folder / "strings.xml").getroot()
    return {item.attrib["name"]: item for item in root if item.get("translatable") != "false"}


class LocalizationTest(unittest.TestCase):
    def test_simplified_chinese(self):
        english = resources("values")
        chinese = resources("values-b+zh+Hans")
        self.assertEqual(english.keys(), chinese.keys())
        for key, original in english.items():
            with self.subTest(key=key):
                translated = chinese[key]
                self.assertEqual(original.tag, translated.tag)
                if original.tag == "plurals":
                    # Chinese only needs "other". Each English form must accept the same count.
                    other = translated.find("item[@quantity='other']")
                    self.assertIsNotNone(other)
                    for form in original:
                        self.check_text(form.text, other.text)
                else:
                    self.check_text(original.text, translated.text)

    def check_text(self, english, chinese):
        self.assertTrue(english and chinese)
        self.assertNotRegex(english, r"[\u4e00-\u9fff]")
        self.assertCountEqual(PLACEHOLDER.findall(english), PLACEHOLDER.findall(chinese))
        self.assertEqual(english.count(r"\n"), chinese.count(r"\n"))


if __name__ == "__main__":
    unittest.main()
