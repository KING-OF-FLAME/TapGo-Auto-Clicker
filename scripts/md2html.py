#!/usr/bin/env python3
"""Minimal Markdown -> standalone HTML converter for the privacy policy (headings, lists, tables, bold, links).

Usage: python3 scripts/md2html.py docs/PRIVACY_POLICY.md docs/PRIVACY_POLICY.html "TapGo Privacy Policy"
"""
import html
import re
import sys

NUM = re.compile(r"^\d+\. ")


def inline(s):
    s = html.escape(s, quote=False)
    s = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", s)
    s = re.sub(r"(?<![\w/])_(.+?)_(?!\w)", r"<em>\1</em>", s)
    s = re.sub(r"`(.+?)`", r"<code>\1</code>", s)
    s = re.sub(r"(https://[^\s<)]+)", r'<a href="\1">\1</a>', s)
    return s


def convert(md):
    out, table, state = [], [], {"list": None}

    def close():
        if state["list"]:
            out.append("</%s>" % state["list"])
            state["list"] = None

    def flush():
        if not table:
            return
        rows = [r for r in table if not re.match(r"^\|[-| :]+\|$", r)]
        out.append("<table>")
        for i, r in enumerate(rows):
            tag = "th" if i == 0 else "td"
            cells = [c.strip() for c in r.strip().strip("|").split("|")]
            out.append("<tr>" + "".join("<%s>%s</%s>" % (tag, inline(c), tag) for c in cells) + "</tr>")
        out.append("</table>")
        table.clear()

    def item(kind, text):
        if state["list"] != kind:
            close()
            out.append("<%s>" % kind)
            state["list"] = kind
        out.append("<li>%s</li>" % inline(text))

    for line in md.splitlines():
        if line.startswith("|"):
            close()
            table.append(line)
            continue
        flush()
        if line.startswith("# "):
            close(); out.append("<h1>%s</h1>" % inline(line[2:]))
        elif line.startswith("## "):
            close(); out.append("<h2>%s</h2>" % inline(line[3:]))
        elif line.startswith("### "):
            close(); out.append("<h3>%s</h3>" % inline(line[4:]))
        elif line.startswith("- "):
            item("ul", line[2:])
        elif NUM.match(line):
            item("ol", NUM.sub("", line))
        elif not line.strip():
            close()
        else:
            close(); out.append("<p>%s</p>" % inline(line))
    close()
    flush()
    return "\n".join(out)


TEMPLATE = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>%(title)s</title>
<meta name="description" content="Privacy policy for TapGo - Auto Clicker for Android.">
<style>
:root{--bg:#fbf7f4;--fg:#1f1a18;--muted:#53443f;--accent:#b8341a;--line:#e7dcd6}
@media (prefers-color-scheme:dark){:root{--bg:#0f0e13;--fg:#ede6e3;--muted:#cfc4cc;--accent:#ff8a6b;--line:#2a2630}}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--fg);font:16px/1.6 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:760px;margin:0 auto;padding:32px 16px 64px}
h1{font-size:1.9rem;line-height:1.2}h2{margin-top:2rem;font-size:1.25rem}
a{color:var(--accent);word-break:break-word}
.table-wrap{overflow-x:auto}
table{border-collapse:collapse;width:100%%;font-size:.95rem}
th,td{border:1px solid var(--line);padding:8px;text-align:left;vertical-align:top}
nav{margin-bottom:24px}
</style>
</head>
<body><main>
<nav><a href="index.html">&larr; TapGo home</a></nav>
%(body)s
</main></body></html>
"""


if __name__ == "__main__":
    src, dst = sys.argv[1], sys.argv[2]
    title = sys.argv[3] if len(sys.argv) > 3 else "Privacy Policy"
    body = convert(open(src, encoding="utf-8").read())
    body = body.replace("<table>", '<div class="table-wrap"><table>').replace("</table>", "</table></div>")
    open(dst, "w", encoding="utf-8").write(TEMPLATE % {"title": title, "body": body})
