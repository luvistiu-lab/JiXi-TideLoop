import glob
import os
import re

base_dir = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
dist_dir = os.path.join(base_dir, "dist")
html = open(os.path.join(dist_dir, "index.html"), encoding="utf-8").read()
css = open(glob.glob(os.path.join(dist_dir, "assets", "*.css"))[0], encoding="utf-8").read()
js = open(glob.glob(os.path.join(dist_dir, "assets", "*.js"))[0], encoding="utf-8").read()

html = re.sub(r'<link rel="stylesheet"[^>]+>', lambda _: f"<style>{css}</style>", html)
html = re.sub(r'<script type="module"[^>]+></script>', lambda _: f'<script type="module">{js}</script>', html)
html = re.sub(r'<link rel="manifest"[^>]+>', "", html)
html = re.sub(r'<link rel="icon"[^>]+>', "", html)

out_path = os.path.join(base_dir, "LexiFlow-Web.html")
with open(out_path, "w", encoding="utf-8") as f:
    f.write(html)
print(f"Generated {out_path} ({len(html.encode('utf-8'))} bytes)")
