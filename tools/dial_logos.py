"""Prepares the station logos for the dial: trimmed, without square corners, readable on any colour.

Run from the repository root after changing artwork: python3 tools/dial_logos.py  (needs pillow, numpy, opencv)
"""
import json
import os

import cv2
import numpy as np
from PIL import Image, ImageDraw

ASSETS = "app/src/main/assets/"
PAD = 22  # Room for outline and shadow. Keep in step with CarDialRenderer.LOGO_PAD.


def prepare(source):
    image = Image.open(source).convert("RGBA")
    image = image.crop(image.getchannel("A").point(lambda v: 255 * (v > 16)).getbbox())
    if (np.array(image)[..., 3] > 200).mean() > .93:  # A filled rectangle: round its corners.
        mask = Image.new("L", (image.width * 4, image.height * 4), 0)
        ImageDraw.Draw(mask).rounded_rectangle(
            [0, 0, mask.width - 1, mask.height - 1], int(min(mask.size) * .13), 255)
        mask = np.array(mask.resize(image.size, Image.LANCZOS))
        image.putalpha(Image.fromarray(np.minimum(np.array(image.getchannel("A")), mask)))
    canvas = Image.new("RGBA", (image.width + 2 * PAD, image.height + 2 * PAD))
    canvas.paste(image, (PAD, PAD))
    pixels = np.array(canvas).astype(np.float32)
    alpha = pixels[..., 3].astype(np.uint8)
    solid = (alpha > 128).astype(np.uint8)
    edge = (solid == 1) & (cv2.erode(solid, np.ones((5, 5))) == 0)
    dark = ((pixels[..., :3] @ [.2126, .7152, .0722])[edge] < 85).mean() > .42

    def under(mask, colour, opacity):
        mask = np.clip(mask / 255 * opacity, 0, 1)[..., None]
        top = pixels[..., 3:] / 255
        total = top + mask * (1 - top)
        pixels[..., :3] = (pixels[..., :3] * top + np.array(colour) * mask * (1 - top)) / np.maximum(total, 1e-4)
        pixels[..., 3:] = total * 255

    if dark:  # Dark logos get a thin light outline and a soft glow.
        kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (5, 5))
        outline = cv2.GaussianBlur(cv2.dilate(alpha, kernel), (0, 0), .7).astype(np.float32)
        under(outline, (255, 255, 255), .92)
        under(cv2.GaussianBlur(outline, (0, 0), 7), (255, 255, 255), .55)
    else:
        under(np.roll(cv2.GaussianBlur(alpha.astype(np.float32), (0, 0), 6), 4, 0), (0, 0, 0), .75)
    return Image.fromarray(np.clip(pixels, 0, 255).astype(np.uint8))


for game in json.load(open(ASSETS + "catalog.json")):
    folder = f"{ASSETS}art/dial/{game['id']}"
    os.makedirs(folder, exist_ok=True)
    for station in game["stations"]:
        prepare(f"{ASSETS}art/stations/{game['id']}/{station['id']}.webp").save(
            f"{folder}/{station['id']}.webp", quality=90, method=6)
