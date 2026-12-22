#!/usr/bin/env python3
"""Draws the ContainerExport icon from the textures in a Minecraft 26.3 client jar. Needs NumPy and Pillow.

    python3 render.py <minecraft 26.3 client jar>
"""
import io
import math
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
TEXTURES = "assets/minecraft/textures/"
SIZE = 1024
SUPERSAMPLING = 2
FILL = 0.94
LID_ANGLE = 1.15
YAW, PITCH = 32, 24
MIN_ALPHA = 25
OUTPUTS = {
    "docs/icon/icon.png": 1024,
    "docs/icon/icon-128.png": 128,
    "common/src/main/resources/assets/containerexport/icon.png": 128,
}


def move(x, y, z):
    matrix = np.eye(4)
    matrix[:3, 3] = x, y, z
    return matrix


def turn_x(angle):
    c, s = math.cos(angle), math.sin(angle)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1.0]])


def turn_y(angle):
    c, s = math.cos(angle), math.sin(angle)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1.0]])


def box(matrix, origin, size, uv, texture, glow=False):
    """The six faces of a box, with the vertices and UV layout of Minecraft's ModelPart.Cube."""
    x0, y0, z0 = origin
    w, h, d = size
    x1, y1, z1 = x0 + w, y0 + h, z0 + d
    u, v = uv
    near = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)]
    far = [(x, y, z1) for x, y, _ in near]
    us = [u, u + d, u + d + w, u + d + 2 * w, u + 2 * d + w, u + 2 * d + 2 * w]
    vs = [v, v + d, v + d + h]
    faces = (
        ([far[1], far[0], near[0], near[1]], us[1], vs[0], us[2], vs[1]),
        ([near[2], near[3], far[3], far[2]], us[2], vs[1], us[3], vs[0]),
        ([near[0], far[0], far[3], near[3]], us[0], vs[1], us[1], vs[2]),
        ([near[1], near[0], near[3], near[2]], us[1], vs[1], us[2], vs[2]),
        ([far[1], near[1], near[2], far[2]], us[2], vs[1], us[4], vs[2]),
        ([far[0], far[1], far[2], far[3]], us[4], vs[1], us[5], vs[2]),
    )
    for points, u0, v0, u1, v1 in faces:
        corners = np.array([(matrix @ np.array([*point, 1.0]))[:3] for point in points])
        yield corners, [(u1, v0), (u0, v0), (u0, v1), (u1, v1)], texture, glow


def chest(texture):
    """ChestModel's single chest with its lid open, turned so the lock faces the viewer."""
    base = turn_x(math.pi)
    lid = base @ move(0, 9, 1) @ turn_x(-LID_ANGLE)
    yield from box(base, (1, 0, 1), (14, 10, 14), (0, 19), texture)
    yield from box(lid, (1, 0, 0), (14, 5, 14), (0, 0), texture)
    yield from box(lid, (7, -2, 14), (2, 4, 1), (0, 0), texture)


def sprite(matrix, texture):
    """An item sprite extruded one texel deep, as the game draws it."""
    height, width = texture.shape[:2]
    for y in range(height):
        for x in range(width):
            if texture[y, x, 3] > MIN_ALPHA:
                texel = np.broadcast_to(texture[y, x], (2, 4, 4))
                yield from box(matrix, (x - width / 2, y - height / 2, -0.5), (1, 1, 1), (0, 0), texel, glow=True)


def brightness(normal):
    """Light from the upper left, in front."""
    key = 0.42 + 0.62 * max(0, normal @ np.array([-0.35, -0.75, -0.56]) / 0.999)
    rim = 0.12 * max(0, normal @ np.array([0.6, -0.3, -0.74]))
    return min(1, min(1.0, key + rim) * 1.12)


def rasterise(faces, view):
    """Orthographic render with a depth buffer: x right, y down, z away from the viewer."""
    n = SIZE * SUPERSAMPLING
    faces = [((view[:3, :3] @ corners.T).T, uvs, texture, glow) for corners, uvs, texture, glow in faces]
    points = np.concatenate([corners for corners, *_ in faces])
    low, high = points.min(0), points.max(0)
    zoom = n * FILL / max(high[0] - low[0], high[1] - low[1])
    offset = np.array([n / 2, n / 2]) - zoom * (low[:2] + high[:2]) / 2
    image = np.zeros((n, n, 4))
    depth = np.full((n, n), 1e9)
    for corners, uvs, texture, glow in faces:
        normal = np.cross(corners[1] - corners[0], corners[3] - corners[0])
        normal /= np.linalg.norm(normal)
        shade = 1.0 if glow else brightness(normal if normal[2] < 0 else -normal)

        flat = corners[:, :2] * zoom + offset
        e1, e2 = flat[1] - flat[0], flat[3] - flat[0]
        area = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(area) < 1e-6:
            continue
        x0, y0 = np.maximum(np.floor(flat.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(flat.max(0)).astype(int) + 1, n)
        ys, xs = np.mgrid[y0:y1, x0:x1]
        dx, dy = xs + 0.5 - flat[0][0], ys + 0.5 - flat[0][1]
        a = (dx * e2[1] - dy * e2[0]) / area
        b = (e1[0] * dy - e1[1] * dx) / area
        z = corners[0][2] + a * (corners[1][2] - corners[0][2]) + b * (corners[3][2] - corners[0][2])
        u = uvs[0][0] + a * (uvs[1][0] - uvs[0][0]) + b * (uvs[3][0] - uvs[0][0])
        v = uvs[0][1] + a * (uvs[1][1] - uvs[0][1]) + b * (uvs[3][1] - uvs[0][1])
        height, width = texture.shape[:2]
        colour = texture[np.clip(np.floor(v), 0, height - 1).astype(int), np.clip(np.floor(u), 0, width - 1).astype(int)]

        window = depth[y0:y1, x0:x1]
        seen = (a >= 0) & (a < 1) & (b >= 0) & (b < 1) & (z < window - 1e-6) & (colour[..., 3] > MIN_ALPHA)
        window[seen] = z[seen]
        opaque = np.full(colour.shape[:2] + (1,), 255.0)
        image[y0:y1, x0:x1][seen] = np.concatenate([colour[..., :3] * shade, opaque], -1)[seen]
    return Image.fromarray(image.clip(0, 255).astype(np.uint8))


def shrink(image, size):
    return image.convert("RGBa").resize((size, size), Image.BOX).convert("RGBA")


def draw(jar):
    def texture(name):
        return np.asarray(Image.open(io.BytesIO(jar.read(TEXTURES + name))).convert("RGBA"), float)

    paper = move(8, -15, -8) @ np.diag([0.95, 0.95, 0.95, 1])
    faces = [*chest(texture("entity/chest/normal.png")), *sprite(paper, texture("item/paper.png"))]
    view = turn_x(math.radians(PITCH)) @ turn_y(math.radians(YAW))
    return shrink(rasterise(faces, view), SIZE)


def main():
    if len(sys.argv) != 2:
        sys.exit("usage: render.py <minecraft 26.3 client jar>")
    with zipfile.ZipFile(sys.argv[1]) as jar:
        icon = draw(jar)
    for path, size in OUTPUTS.items():
        (icon if size == SIZE else shrink(icon, size)).save(ROOT / path)


if __name__ == "__main__":
    main()
