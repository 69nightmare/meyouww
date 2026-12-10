"""Locate the emulator's pen stroke and verify the eraser leaves ink on both sides."""
import sys
from PIL import Image

image = Image.open(sys.argv[1]).convert("RGB")
width, height = image.size
left, middle, right = (width * percent // 100 for percent in (30, 50, 70))
ink = (190, 50, 108)
if len(sys.argv) == 2:
    rows = [y for y in range(height) if all(image.getpixel((x, y)) == ink for x in range(left, right, 4))]
    assert rows, "The horizontal pen stroke was not rendered"
    print(rows[len(rows) // 2])
else:
    y = int(sys.argv[2])
    assert all(image.getpixel((x, y)) == ink for x in (left, right)), "Erasing removed the ends of the stroke"
    assert image.getpixel((middle, y)) != ink, "The eraser did not clear the touched section"
