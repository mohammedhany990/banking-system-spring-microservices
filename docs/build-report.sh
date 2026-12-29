#!/usr/bin/env bash
# Build docs/Engineering-Report.pdf from docs/Engineering-Report.md.
#
# The Markdown is the source: the prose, the tables and the diagram reference live there and are
# edited there. This script counts the facts from the code, substitutes them into the text, turns
# the endpoint appendix into a table from the controllers themselves, and renders the result with
# pandoc and wkhtmltopdf.
#
# It exists because the released PDF drifted: it said 33 migrations while the tree had 35, because
# the number was typed into a document by hand. Nothing here is typed twice.
#
# Usage: bash docs/build-report.sh
set -euo pipefail
cd "$(dirname "$0")/.."

command -v pandoc >/dev/null || { echo "pandoc is needed" >&2; exit 1; }
command -v wkhtmltopdf >/dev/null || { echo "wkhtmltopdf is needed" >&2; exit 1; }

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

python3 docs/report-facts.py > "$work/facts.json"

# The counted facts are committed next to the report, so a change in the code that moves a number
# shows up as a diff in a text file rather than as a PDF nobody re-read.
python3 - "$work" <<'KEEP'
import json
import sys
work = sys.argv[1]
data = json.load(open(f"{work}/facts.json", encoding="utf-8"))
facts = {key: value for key, value in data["facts"].items() if key != "commit"}
with open("docs/report-facts.json", "w", encoding="utf-8") as handle:
    json.dump(facts, handle, indent=2, sort_keys=True)
    handle.write("\n")
KEEP

python3 - "$work" <<'PY'
import json
import sys
from datetime import date

work = sys.argv[1]
data = json.load(open(f"{work}/facts.json", encoding="utf-8"))
facts = dict(data["facts"])
facts["date"] = date.today().strftime("%-d %B %Y")

rows = data["endpoints"]
# Two services can declare a controller of the same name (the admin area's backend forwards the
# same paths the domain services serve). Where that happens the module is named, so two identical
# rows cannot read as a mistake in the report.
seen = {}
for row in rows:
    seen[row["controller"]] = seen.get(row["controller"], set()) | {row["module"]}
lines = ["| Controller | Method | Path | Handler |", "|:---------------------------|:---------|:-------------------------------------------|:-----------------------------|"]
for row in rows:
    name = row["controller"]
    if len(seen[name]) > 1:
        name = f"{name} ({row['module']})"
    lines.append(f"| {name} | {row['method']} | `{row['path']}` | {row['handler']} |")
facts["appendix"] = "\n".join(lines)

text = open("docs/Engineering-Report.md", encoding="utf-8").read()
for key, value in facts.items():
    text = text.replace("{{" + key + "}}", str(value))

left = [part.split("}}")[0] for part in text.split("{{")[1:]]
if left:
    raise SystemExit("these placeholders have no fact behind them: " + ", ".join(left))

open(f"{work}/report.md", "w", encoding="utf-8").write(text)
print(f"facts: {facts['business_services']} services, {facts['controllers']} controllers, "
      f"{facts['endpoints']} endpoints, {facts['tables']} tables, {facts['migrations']} migrations, "
      f"{facts['java_tests']} tests in {facts['test_classes']} classes, {facts['screens']} screens")
PY

cp docs/report.css "$work/report.css"
cp docs/architecture.svg "$work/architecture.svg"

pandoc "$work/report.md" -f markdown -t html5 -o "$work/body.html"

cat > "$work/report.html" <<HTML
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Hany Bank: Engineering Report</title>
<link rel="stylesheet" href="report.css">
</head>
<body>
<div class="titleblock">
  <div class="kicker">Hany Bank</div>
  <h1>Engineering Report</h1>
  <div class="subtitle">A microservices banking back end, and the decisions behind it</div>
</div>
HTML
cat "$work/body.html" >> "$work/report.html"
printf '</body>\n</html>\n' >> "$work/report.html"

wkhtmltopdf --quiet \
    --enable-local-file-access \
    --page-size A4 \
    --margin-top 18mm --margin-bottom 18mm --margin-left 17mm --margin-right 17mm \
    "$work/report.html" docs/Engineering-Report.pdf

echo "wrote docs/Engineering-Report.pdf ($(pdfinfo docs/Engineering-Report.pdf | awk '/^Pages/{print $2}') pages)"
