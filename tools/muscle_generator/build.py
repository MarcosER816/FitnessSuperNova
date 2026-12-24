"""Joins src/page.html and the numbered scripts, in order, into one page.

    python3 tools/muscle_generator/build.py            -> tools/muscle_generator/index.html
    python3 tools/muscle_generator/build.py OUT.html   -> any other place

The page works on its own in a browser (it builds the figure itself). It is the reference the app's native engine
(app/.../avatar) was ported from: the tools serve it with the app's assets (the saved figure, body.bin) to bake the
figure, export the engine's tables and check the Kotlin port against it.
"""
import glob
import os
import sys

here = os.path.dirname(os.path.abspath(__file__))
root = os.path.dirname(os.path.dirname(here))
out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(here, 'index.html')
js = '\n'.join(open(f, encoding='utf-8').read().rstrip() for f in sorted(glob.glob(os.path.join(here, 'src', '[0-9][0-9]_*.js'))))
page = open(os.path.join(here, 'src', 'page.html'), encoding='utf-8').read().replace('/*JS*/', js)
os.makedirs(os.path.dirname(out), exist_ok=True)
with open(out, 'w', encoding='utf-8') as f:
    f.write(page)
print(out, 'written,', len(page), 'bytes')
