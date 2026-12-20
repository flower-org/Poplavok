#!/usr/bin/env python3
"""Fails unless Ephemra's database tests actually ran.

MySqlEphemraStoreIT skips itself when no database is configured, so a green Gradle build alone proves nothing
about it. This reads the JUnit XML results and fails if:

- there are no results, or a test failed;
- a required test class ran no tests, or a required test method didn't pass (e.g. because it was removed or
  renamed);
- any test anywhere was skipped, unless its reason is explicitly allowed.

Usage: check-ephemra-tests.py RESULTS_DIR [--require CLASS | CLASS.METHOD]... [--allow-skip REASON]...

A class is matched by its simple or fully qualified name. A name whose last part starts with a lowercase letter is a
method, e.g. MySqlEphemraStoreIT.someTest, without parentheses.
"""

import argparse
import glob
import os
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("results_dir")
    parser.add_argument(
        "--require", action="append", default=[], help="a class that must have passed tests, or a method that must pass"
    )
    parser.add_argument("--allow-skip", action="append", default=[], help="skip message that's allowed")
    args = parser.parse_args()

    files = sorted(glob.glob(os.path.join(args.results_dir, "TEST-*.xml")))
    if not files:
        print(f"no JUnit results in {args.results_dir}")
        return 1

    problems = []
    ran = {}
    passed_methods = set()
    total = skipped_allowed = 0
    for path in files:
        for case in ET.parse(path).getroot().iter("testcase"):
            cls = case.get("classname", "")
            name = f"{cls.rsplit('.', 1)[-1]}.{case.get('name')}"
            total += 1
            outcome = "passed"
            for child in case:
                if child.tag in ("failure", "error"):
                    outcome = child.tag
                    problems.append(f"{child.tag}: {name}: {child.get('message', '')[:200]}")
                elif child.tag == "skipped":
                    outcome = "skipped"
                    message = child.get("message", "")
                    if any(reason in message for reason in args.allow_skip):
                        skipped_allowed += 1
                    else:
                        problems.append(f"skipped: {name}: {message or '(no reason given)'}")
            if outcome == "passed":
                ran[cls] = ran.get(cls, 0) + 1
                method = case.get("name", "").removesuffix("()")
                passed_methods.add(f"{cls}.{method}")
                passed_methods.add(f"{cls.rsplit('.', 1)[-1]}.{method}")

    for required in args.require:
        if required in passed_methods:
            print(f"{required}: passed")
            continue
        if "." in required and required.rsplit(".", 1)[-1][:1].islower():
            problems.append(f"required: {required} didn't pass, or didn't run")
            continue
        count = sum(n for cls, n in ran.items() if cls == required or cls.endswith("." + required))
        if count == 0:
            problems.append(f"required: {required} ran no tests")
        else:
            print(f"{required}: {count} passed")

    print(f"{total} tests, {skipped_allowed} skipped as allowed")
    for problem in problems:
        print(problem)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
