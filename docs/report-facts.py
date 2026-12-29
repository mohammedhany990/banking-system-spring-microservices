#!/usr/bin/env python3
"""Count the report's facts from the source, and list the endpoints the appendix prints.

The report says its numbers are counted from the source, not estimated. That was true when it
was written by hand and stopped being true the moment the code moved: the released PDF says 33
migrations while the tree has 35. This script is the counting, so the sentence stays true and a
number can never be typed wrong again. It prints JSON on stdout; build-report.sh substitutes it
into the Markdown.
"""

import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

PLATFORM = {"api-gateway", "eureka-server", "config-server"}
MAPPING = re.compile(r"@(Get|Post|Put|Patch|Delete)Mapping(?:\(\s*\"([^\"]*)\"\s*\))?\s*$")
HANDLER = re.compile(r"public\s+[^=;]*?\s(\w+)\s*\(")
CLASS = re.compile(r"^public\s+class\s+(\w+)")


def java_files():
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in {"node_modules", "target", ".git", "frontend"}]
        if "/src/main/java/" not in base.replace(os.sep, "/") + "/":
            continue
        for name in files:
            if name.endswith(".java"):
                yield os.path.join(base, name)


def module_of(path):
    rel = os.path.relpath(path, ROOT)
    return rel.split(os.sep)[0]


def services():
    """A service is a module that starts a Spring Boot application."""
    found = set()
    for path in java_files():
        text = open(path, encoding="utf-8").read()
        if "@SpringBootApplication" in text:
            found.add(module_of(path))
    return sorted(found)


def controllers():
    """Every class annotated @RestController, with the endpoints it declares.

    @RestControllerAdvice is a different annotation and is not a controller, so the match is on
    the annotation standing alone on its line.
    """
    rows = []
    names = set()
    for path in java_files():
        text = open(path, encoding="utf-8").read()
        if not re.search(r"^@RestController\s*$", text, re.M):
            continue
        base = ""
        match = re.search(r"^@RequestMapping\(\s*\"([^\"]*)\"\s*\)\s*$", text, re.M)
        if match:
            base = match.group(1)
        name = None
        for line in text.splitlines():
            found = CLASS.match(line.strip())
            if found:
                name = found.group(1)
                break
        if name is None:
            name = os.path.basename(path)[: -len(".java")]
        names.add(name)
        lines = text.splitlines()
        for index, line in enumerate(lines):
            hit = MAPPING.match(line.strip())
            if not hit:
                continue
            verb = hit.group(1).upper()
            tail = hit.group(2) or ""
            handler = ""
            for later in lines[index + 1:]:
                call = HANDLER.search(later)
                if call:
                    handler = call.group(1)
                    break
            rows.append({
                "controller": name,
                "module": module_of(path),
                "method": verb,
                "path": base + tail,
                "handler": handler,
            })
    # A reader looks a line up by controller, then by path, and does not care that Java sorts
    # upper case before lower; the order here is the order a person reads.
    rows.sort(key=lambda row: (row["controller"].lower(), row["path"], row["method"], row["module"]))
    return rows, sorted(names)


def sql_files():
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in {"node_modules", "target", ".git"}]
        if "/src/main/resources/db" not in base.replace(os.sep, "/"):
            continue
        for name in files:
            if name.endswith(".sql"):
                yield os.path.join(base, name)


def tables():
    count = 0
    for path in sql_files():
        text = open(path, encoding="utf-8").read()
        count += len(re.findall(r"create\s+table\s+(?:if\s+not\s+exists\s+)?", text, re.I))
    return count


def migrations():
    found = []
    for path in sql_files():
        if os.path.basename(os.path.dirname(path)) == "migration" and os.path.basename(path).startswith("V"):
            found.append(path)
    return len(found)


def databases():
    """The stack runs one PostgreSQL server; the databases are created by db/init.sql."""
    path = os.path.join(ROOT, "db", "init.sql")
    text = open(path, encoding="utf-8").read()
    return len(re.findall(r"create\s+database\s+(?:if\s+not\s+exists\s+)?[\"']?[\w-]+", text, re.I))


def tests():
    methods = 0
    classes = set()
    for base, dirs, files in os.walk(ROOT):
        dirs[:] = [d for d in dirs if d not in {"node_modules", "target", ".git", "frontend"}]
        if "/src/test/java/" not in base.replace(os.sep, "/") + "/":
            continue
        for name in files:
            if not name.endswith(".java"):
                continue
            path = os.path.join(base, name)
            text = open(path, encoding="utf-8").read()
            found = len(re.findall(r"^\s*@Test\b", text, re.M))
            if found:
                methods += found
                classes.add(path)
    return methods, len(classes)


def screens():
    path = os.path.join(ROOT, "frontend", "src", "app", "app.routes.ts")
    text = open(path, encoding="utf-8").read()
    return len(re.findall(r"component:", text))


def commit():
    return subprocess.run(["git", "-C", ROOT, "rev-parse", "--short", "HEAD"],
                          capture_output=True, text=True, check=True).stdout.strip()


def main():
    rows, names = controllers()
    boot = services()
    business = [name for name in boot if name not in PLATFORM]
    methods, classes = tests()
    facts = {
        "commit": commit(),
        "business_services": len(business),
        "platform_processes": len([name for name in boot if name in PLATFORM]),
        "controllers": len(names),
        "endpoints": len(rows),
        "databases": databases(),
        "tables": tables(),
        "migrations": migrations(),
        "java_tests": methods,
        "test_classes": classes,
        "screens": screens(),
        "business_service_list": ", ".join(business),
        "platform_list": ", ".join(sorted(name for name in boot if name in PLATFORM)),
    }
    json.dump({"facts": facts, "endpoints": rows}, sys.stdout, indent=2)
    sys.stdout.write("\n")


if __name__ == "__main__":
    main()
