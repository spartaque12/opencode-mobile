#!/usr/bin/env python3
"""Puts the pictures ReadmeShotsTest drew (app/build/shots/readme) into docs/readme as WebP, 720 px wide."""
import glob
import os
from PIL import Image

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
for f in sorted(glob.glob("app/build/shots/readme/*.png")):
    i = Image.open(f).convert("RGB")
    out = "docs/readme/" + os.path.basename(f)[:-4] + ".webp"
    i.resize((720, round(i.height * 720 / i.width)), Image.LANCZOS).save(out, quality=88, method=6)
    print(out)
