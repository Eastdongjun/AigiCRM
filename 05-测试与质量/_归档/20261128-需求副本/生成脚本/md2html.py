# -*- coding: utf-8 -*-
"""极简 Markdown → 单文件 HTML（标题/表格/代码/引用/列表/行内格式 + 侧边目录）。"""
import html, re, sys
from pathlib import Path

src = Path(sys.argv[1]); out = Path(sys.argv[2])
lines = src.read_text(encoding='utf-8').splitlines()

def inline(s):
    s = html.escape(s, quote=False)
    s = re.sub(r'`([^`]+)`', r'<code>\1</code>', s)
    s = re.sub(r'\*\*([^*]+)\*\*', r'<strong>\1</strong>', s)
    s = re.sub(r'\[([^\]]+)\]\(([^)]+)\)', r'<a href="\2">\1</a>', s)
    return s

toc = []          # (level, id, text)
body = []
i = 0
n = len(lines)
in_code = False
code_buf = []
list_stack = []   # ('ul', indent)

def close_lists():
    while list_stack:
        body.append(f'</{list_stack.pop()}>')

while i < n:
    ln = lines[i]
    if ln.strip().startswith('```'):
        if not in_code:
            in_code = True; code_buf = []
        else:
            in_code = False
            body.append('<pre><code>' + html.escape('\n'.join(code_buf)) + '</code></pre>')
        i += 1; continue
    if in_code:
        code_buf.append(ln); i += 1; continue

    if not ln.strip():
        close_lists(); i += 1; continue

    m = re.match(r'^(#{1,6})\s+(.*)$', ln)
    if m:
        close_lists()
        lvl = len(m.group(1)); text = m.group(2).strip()
        hid = f'h-{len(toc)+1}'
        body.append(f'<h{lvl} id="{hid}">{inline(text)}</h{lvl}>')
        if lvl in (2, 3):
            toc.append((lvl, hid, text))
        i += 1; continue

    if ln.startswith('---') and set(ln.strip()) <= {'-'}:
        close_lists(); body.append('<hr>'); i += 1; continue

    if ln.lstrip().startswith('>'):
        close_lists()
        buf = []
        while i < n and lines[i].lstrip().startswith('>'):
            buf.append(lines[i].lstrip()[1:].lstrip()); i += 1
        body.append('<blockquote>' + '<br>'.join(inline(x) for x in buf) + '</blockquote>')
        continue

    # 表格：当前行以 | 开头，下一行是分隔行
    if ln.strip().startswith('|') and i + 1 < n and re.match(r'^\s*\|?[\s:|-]+\|?\s*$', lines[i+1]):
        close_lists()
        rows = []
        while i < n and lines[i].strip().startswith('|'):
            rows.append(lines[i].strip()); i += 1
        def cells(row):
            row = row.strip()
            if row.startswith('|'): row = row[1:]
            if row.endswith('|'): row = row[:-1]
            return [c.strip() for c in row.split('|')]
        head = cells(rows[0]); data = [cells(r) for r in rows[2:]]
        html_t = ['<div class="tw"><table><thead><tr>'] + [f'<th>{inline(c)}</th>' for c in head] + ['</tr></thead><tbody>']
        for r in data:
            html_t.append('<tr>' + ''.join(f'<td>{inline(c)}</td>' for c in r) + '</tr>')
        html_t.append('</tbody></table></div>')
        body.append(''.join(html_t)); continue

    # 列表（支持两级缩进）
    m = re.match(r'^(\s*)-\s+(.*)$', ln)
    if m:
        indent = len(m.group(1))
        if not list_stack:
            body.append('<ul>'); list_stack.append('ul'); list_stack.append(indent)
        elif indent > list_stack[-1]:
            body.append('<ul>'); list_stack.append('ul'); list_stack.append(indent)
        elif indent < list_stack[-1]:
            while len(list_stack) > 2 and indent < list_stack[-1]:
                body.append(f'</{list_stack.pop()}>'); list_stack.pop()
            if not list_stack:
                body.append('<ul>'); list_stack += ['ul', indent]
        body.append(f'<li>{inline(m.group(2))}</li>')
        i += 1; continue

    close_lists()
    buf = [ln.strip()]
    i += 1
    while i < n and lines[i].strip() and not re.match(r'^(#{1,6}\s|\||>|\s*-\s|```|---)', lines[i].strip()):
        buf.append(lines[i].strip()); i += 1
    body.append(f'<p>{inline(" ".join(buf))}</p>')

close_lists()

toc_html = ['<nav class="toc"><div class="toc-title">目录</div>']
for lvl, hid, text in toc:
    cls = 't2' if lvl == 2 else 't3'
    toc_html.append(f'<a class="{cls}" href="#{hid}">{html.escape(text)}</a>')
toc_html.append('</nav>')

doc = f"""<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>AIGICRM 需求规格书 v1</title>
<style>
:root{{--ink:#1d2b3a;--muted:#5b6b7c;--line:#d9e2ec;--brand:#1f4e79;--bg:#f7f9fc;--code:#eef3f8;}}
*{{box-sizing:border-box}}
body{{margin:0;background:var(--bg);color:var(--ink);font:14px/1.7 "PingFang SC","Hiragino Sans GB","Microsoft YaHei",Arial,sans-serif}}
.toc{{position:fixed;top:0;left:0;bottom:0;width:300px;overflow:auto;background:#fff;border-right:1px solid var(--line);padding:18px 14px 40px}}
.toc-title{{font:700 16px/1.4 Arial,"PingFang SC",sans-serif;color:var(--brand);margin:0 0 10px}}
.toc a{{display:block;color:var(--muted);text-decoration:none;border-radius:4px;padding:3px 8px;font-size:12.5px}}
.toc a:hover{{background:#eef4fb;color:var(--brand)}}
.toc .t2{{font-weight:700;color:var(--ink);margin-top:8px}}
.toc .t3{{padding-left:20px}}
main{{margin-left:300px;padding:36px 48px 80px;max-width:1180px}}
h1{{font-size:28px;line-height:1.35;color:var(--brand);margin:0 0 8px}}
h2{{font-size:21px;color:var(--brand);border-left:5px solid var(--brand);padding-left:10px;margin:38px 0 14px}}
h3{{font-size:17px;color:#24486d;margin:26px 0 10px}}
h4{{font-size:15px;margin:20px 0 8px}}
h5{{font-size:13.5px;margin:16px 0 6px;color:#2f5b85}}
p{{margin:8px 0}}
blockquote{{margin:12px 0;padding:10px 14px;background:#eef4fb;border-left:4px solid #7aa7d4;color:#33475b}}
hr{{border:0;border-top:1px solid var(--line);margin:26px 0}}
code{{background:var(--code);padding:1px 5px;border-radius:3px;font-family:"SFMono-Regular",Consolas,monospace;font-size:12.5px}}
pre{{background:#0f2233;color:#e6edf3;padding:14px 16px;border-radius:8px;overflow:auto;font-size:12.5px;line-height:1.55}}
pre code{{background:none;color:inherit;padding:0}}
.tw{{overflow:auto;margin:12px 0;border:1px solid var(--line);border-radius:8px;background:#fff}}
table{{border-collapse:collapse;width:100%;font-size:12px}}
th{{background:var(--brand);color:#fff;text-align:left;padding:7px 9px;font-weight:700;white-space:nowrap}}
td{{padding:6px 9px;border-top:1px solid var(--line);vertical-align:top}}
tbody tr:nth-child(even){{background:#f6f9fc}}
ul{{margin:6px 0 6px 18px;padding:0}}
li{{margin:3px 0}}
a{{color:var(--brand)}}
@media (max-width:900px){{.toc{{display:none}}main{{margin-left:0;padding:20px 16px}}}}
</style></head>
<body>
{''.join(toc_html)}
<main>
{''.join(body)}
</main>
</body></html>"""
out.write_text(doc, encoding='utf-8')
print('wrote', out, 'toc', len(toc), 'bytes', len(doc))
