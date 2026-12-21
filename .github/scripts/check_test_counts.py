"""Fails when a lane ran fewer tests than its floor (added after review, R-11).

Usage: python3 check_test_counts.py "<glob of TEST-*.xml>" <minimum tests>
A lane that silently selects fewer tests (a renamed runner, a wrong include) would otherwise stay green.
Raise the floor deliberately when tests are added; lowering it needs a reason in the commit.
"""
import glob
import sys
import xml.etree.ElementTree as ET


def main(pattern, floor):
    files = sorted(glob.glob(pattern))
    tests = failures = errors = skipped = 0
    for f in files:
        root = ET.parse(f).getroot()
        suites = [root] if root.tag == "testsuite" else root.findall("testsuite")
        for s in suites:
            tests += int(s.get("tests", 0))
            failures += int(s.get("failures", 0))
            errors += int(s.get("errors", 0))
            skipped += int(s.get("skipped", 0))
    print(f"{pattern}: {len(files)} report file(s), {tests} tests, {failures} failures, {errors} errors, {skipped} skipped"
          f" (floor {floor})")
    if tests < floor:
        print(f"::error::only {tests} tests ran, below the floor of {floor}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], int(sys.argv[2])))
