"""A small creature workshop: parts in, a Java model, a texture and a picture out.

A model is a tree of Parts in Minecraft's own model space (y down, 16 units to a
block, feet at y=24). Each cube names a material, and materials paint whole
faces, so nobody ever places a pixel by coordinate: move a cube, resize it, and
its texture is repacked and repainted around it. The preview rasteriser uses the
same UV layout ModelPart does, which is what makes what it draws worth trusting.
"""
import math
import os
import numpy as np
from PIL import Image

FACES = ('top', 'bottom', 'right', 'front', 'left', 'back')


class Cube:
    def __init__(self, o, s, mat, deco=None, grow=0.0):
        self.o, self.s, self.mat, self.deco, self.grow = o, s, mat, deco, grow
        self.uv = None


class Part:
    def __init__(self, name, pivot=(0, 0, 0), rot=(0, 0, 0), cubes=(), kids=()):
        self.name, self.pivot, self.rot = name, pivot, rot
        self.cubes, self.kids = list(cubes), list(kids)

    def walk(self):
        yield self
        for k in self.kids:
            yield from k.walk()

    def find(self, name):
        return next(p for p in self.walk() if p.name == name)


def mirrored(part, suffix_from, suffix_to):
    """The other side of the body: the same part across x=0."""
    def flip(p):
        cubes = [Cube((-c.o[0] - c.s[0], c.o[1], c.o[2]), c.s, c.mat, c.deco, c.grow) for c in p.cubes]
        return Part(p.name.replace(suffix_from, suffix_to), (-p.pivot[0], p.pivot[1], p.pivot[2]),
                    (p.rot[0], -p.rot[1], -p.rot[2]), cubes, [flip(k) for k in p.kids])
    return flip(part)


# ---------------------------------------------------------------- materials

class Material:
    """Paints a face: a palette walked by noise, lit from above, with worn edges."""

    def __init__(self, dark, mid, light, grain=.5, edge=.30, stretch=(1, 1), glow=None, rough=1.0):
        self.ramp = np.array([dark, mid, light], float)
        self.grain, self.edge, self.stretch, self.glow, self.rough = grain, edge, stretch, glow, rough

    def paint(self, h, w, face, rng):
        sy, sx = self.stretch
        n = rng.random((max(1, math.ceil(h / sy)), max(1, math.ceil(w / sx))))
        n = np.repeat(np.repeat(n, sy, 0), sx, 1)[:h, :w]
        n = n * .65 + rng.random((h, w)) * .35
        t = .5 + (n - .5) * self.grain * 2 * self.rough
        shade = {'top': .22, 'front': .04, 'back': -.06, 'left': -.02, 'right': -.02, 'bottom': -.30}[face]
        yy = np.linspace(.10, -.12, h)[:, None] if face not in ('top', 'bottom') else 0
        t = np.clip(t + shade + yy, 0, 1)
        if h > 2 and w > 2:
            e = np.zeros((h, w))
            e[0, :] += self.edge * .8
            e[-1, :] -= self.edge
            e[:, 0] -= self.edge * .35
            e[:, -1] -= self.edge * .35
            t = np.clip(t + e, 0, 1)
        t = np.round(t * 6) / 6
        lo, hi = np.floor(t * 2).astype(int).clip(0, 1), None
        f = (t * 2 - lo)[..., None]
        return self.ramp[lo] * (1 - f) + self.ramp[lo + 1] * f


# ---------------------------------------------------------------- texture

def pack(root, width):
    cubes = [c for p in root.walk() for c in p.cubes]
    order = sorted(cubes, key=lambda c: -(math.ceil(c.s[2]) + math.ceil(c.s[1])))
    x = y = row = 0
    for c in order:
        w, h, d = (max(1, math.ceil(v)) for v in c.s)
        cw, ch = 2 * (w + d), h + d
        if x + cw > width:
            x, y, row = 0, y + row, 0
        c.uv = (x, y)
        x += cw
        row = max(row, ch)
    need = y + row
    height = 32
    while height < need:
        height *= 2
    return height


def face_rects(c):
    u, v = c.uv
    w, h, d = (max(1, math.ceil(k)) for k in c.s)
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h),
            'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}


def paint(root, width, mats, seed=1):
    height = pack(root, width)
    tex = np.zeros((height, width, 4))
    glow = np.zeros((height, width, 4))
    rng = np.random.default_rng(seed)
    for p in root.walk():
        for c in p.cubes:
            m = mats[c.mat]
            for face, (x, y, w, h) in face_rects(c).items():
                rgb = m.paint(h, w, face, rng)
                a = np.ones((h, w))
                g = np.zeros((h, w, 4))
                if m.glow is not None:
                    g[..., :3] = rgb * m.glow
                    g[..., 3] = 1
                if c.deco:
                    c.deco(face, rgb, a, g, rng)
                tex[y:y + h, x:x + w, :3] = rgb
                tex[y:y + h, x:x + w, 3] = a
                glow[y:y + h, x:x + w] = g
    return np.clip(tex, 0, 1), np.clip(glow, 0, 1)


def save(arr, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray((arr * 255).astype(np.uint8), 'RGBA').save(path, optimize=True)


# ---------------------------------------------------------------- java

def java(root, cls, doc, tw, th):
    f = lambda v: ('%.4f' % v).rstrip('0').rstrip('.') + 'F' if v else '0.0F'
    f2 = lambda v: (f(v) if '.' in f(v) else f(v).replace('F', '.0F'))
    out = ['package com.jrpetty.aztecabyss.client.model;', '',
           'import net.minecraft.client.model.geom.PartPose;',
           'import net.minecraft.client.model.geom.builders.CubeDeformation;',
           'import net.minecraft.client.model.geom.builders.CubeListBuilder;',
           'import net.minecraft.client.model.geom.builders.LayerDefinition;',
           'import net.minecraft.client.model.geom.builders.MeshDefinition;',
           'import net.minecraft.client.model.geom.builders.PartDefinition;', '',
           '/**', ' * ' + doc, ' *',
           ' * <p>Written by {@code tools/art/creatures.py} together with its texture: change',
           ' * the shape there and run it again, not here.', ' */',
           'public final class %s {' % cls, '', '    private %s() {' % cls, '    }', '',
           '    public static LayerDefinition create() {',
           '        MeshDefinition mesh = new MeshDefinition();',
           '        PartDefinition root = mesh.getRoot();']

    def emit(p, parent):
        var = p.name
        b = 'CubeListBuilder.create()'
        for c in p.cubes:
            # A face's texels are laid out from the box's own size, so the box is
            # given whole-pixel sides and shrunk back to its real ones; a 12.4
            # wide box left to itself would read its skin 0.6 of a pixel out.
            full = [max(1, math.ceil(k)) for k in c.s]
            org = [o - (n - k) / 2 for o, n, k in zip(c.o, full, c.s)]
            grow = [(k - n) / 2 + c.grow for n, k in zip(full, c.s)]
            b += '\n                .texOffs(%d, %d).addBox(%s%s)' % (
                c.uv[0], c.uv[1], ', '.join(f2(round(float(v), 3)) for v in (*org, *full)),
                ', new CubeDeformation(%s)' % ', '.join(f2(round(v, 3)) for v in grow)
                if any(abs(v) > 1e-6 for v in grow) else '')
        rx, ry, rz = p.rot
        pose = 'PartPose.offsetAndRotation(%s)' % ', '.join(f2(float(v)) for v in (*p.pivot, rx, ry, rz))
        call = '%s.addOrReplaceChild("%s", %s,\n                %s);' % (parent, p.name, b, pose)
        out.append('        ' + ('PartDefinition %s = ' % var if p.kids else '') + call)
        for k in p.kids:
            emit(k, var)
    for k in root.kids:
        emit(k, 'root')
    out += ['        return LayerDefinition.create(mesh, %d, %d);' % (tw, th), '    }', '}', '']
    return '\n'.join(out)


# ---------------------------------------------------------------- preview

def rot_zyx(rx, ry, rz):
    cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
    X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Z @ Y @ X


def render(root, tex, glow, pose=None, yaw=35, pitch=12, size=(420, 520), scale=7.5, centre=(0, 4, 0), bg=(.10, .07, .10)):
    pose = pose or {}
    W, H = size
    img = np.zeros((H, W, 3)) + np.array(bg)
    zb = np.full((H, W), -1e9)
    ya, pa = math.radians(yaw), math.radians(pitch)
    # Model to view: y flips, the creature faces the viewer when yaw is 0.
    flip = np.diag([-1., -1., 1.])
    view = rot_zyx(pa, 0, 0) @ rot_zyx(0, ya + math.pi, 0)
    light = np.array([-.35, .75, .55]); light /= np.linalg.norm(light)
    th, tw = tex.shape[:2]

    def tri(p, uv, shade):
        x0, x1 = int(max(0, math.floor(p[:, 0].min()))), int(min(W - 1, math.ceil(p[:, 0].max())))
        y0, y1 = int(max(0, math.floor(p[:, 1].min()))), int(min(H - 1, math.ceil(p[:, 1].max())))
        if x0 > x1 or y0 > y1:
            return
        X, Y = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
        d = (p[1, 1] - p[2, 1]) * (p[0, 0] - p[2, 0]) + (p[2, 0] - p[1, 0]) * (p[0, 1] - p[2, 1])
        if abs(d) < 1e-9:
            return
        a = ((p[1, 1] - p[2, 1]) * (X - p[2, 0]) + (p[2, 0] - p[1, 0]) * (Y - p[2, 1])) / d
        b = ((p[2, 1] - p[0, 1]) * (X - p[2, 0]) + (p[0, 0] - p[2, 0]) * (Y - p[2, 1])) / d
        c = 1 - a - b
        m = (a >= -1e-6) & (b >= -1e-6) & (c >= -1e-6)
        z = a * p[0, 2] + b * p[1, 2] + c * p[2, 2]
        u = np.clip((a * uv[0, 0] + b * uv[1, 0] + c * uv[2, 0]).astype(int), 0, tw - 1)
        v = np.clip((a * uv[0, 1] + b * uv[1, 1] + c * uv[2, 1]).astype(int), 0, th - 1)
        t, g = tex[v, u], glow[v, u]
        m &= (z > zb[y0:y1 + 1, x0:x1 + 1]) & (t[..., 3] > .1)
        sub, sz = img[y0:y1 + 1, x0:x1 + 1], zb[y0:y1 + 1, x0:x1 + 1]
        col = t[..., :3] * shade + g[..., :3] * g[..., 3:] * 1.0
        sub[m] = np.clip(col, 0, 1)[m]
        sz[m] = z[m]

    def draw(p, M, T):
        rx, ry, rz = p.rot
        dx, dy, dz = 0, 0, 0
        if p.name in pose:
            q = pose[p.name]
            rx, ry, rz = rx + q[0], ry + q[1], rz + q[2]
            if len(q) > 3:
                dx, dy, dz = q[3:6]
        T2 = T + M @ (np.array(p.pivot, float) + (dx, dy, dz))
        M2 = M @ rot_zyx(rx, ry, rz)
        for c in p.cubes:
            g = c.grow
            lo = np.array(c.o, float) - g
            hi = np.array(c.o, float) + np.array(c.s, float) + g
            x0, y0, z0 = lo; x1, y1, z1 = hi
            R = face_rects(c)
            w, h, d = (max(1, math.ceil(k)) for k in c.s)
            quads = {
                'top': [(x1, y0, z1), (x0, y0, z1), (x0, y0, z0), (x1, y0, z0)],
                'bottom': [(x1, y1, z0), (x0, y1, z0), (x0, y1, z1), (x1, y1, z1)],
                'right': [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)],
                'front': [(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)],
                'left': [(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)],
                'back': [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]}
            norm = {'top': (0, -1, 0), 'bottom': (0, 1, 0), 'right': (-1, 0, 0), 'front': (0, 0, -1),
                    'left': (1, 0, 0), 'back': (0, 0, 1)}
            for face, q in quads.items():
                u, v, fw, fh = R[face]
                fu, fv = {'top': (w, d), 'bottom': (w, d), 'right': (d, h), 'left': (d, h)}.get(face, (w, h))
                vtop, vbot = (v, v + fv)
                if face == 'bottom':
                    vtop, vbot = v + fv, v
                uv = np.array([(u + fu, vtop), (u, vtop), (u, vbot), (u + fu, vbot)], float)
                P = np.array([T2 + M2 @ np.array(k, float) for k in q])
                P = (P - np.array(centre)) @ flip.T @ view.T
                n = view @ flip @ M2 @ np.array(norm[face], float)
                s = .52 + .55 * max(0, n @ light) + .10 * abs(n[2])
                S = np.stack([W / 2 + P[:, 0] * scale, H / 2 - P[:, 1] * scale, P[:, 2]], 1)
                tri(S[[0, 1, 2]], uv[[0, 1, 2]], s)
                tri(S[[0, 2, 3]], uv[[0, 2, 3]], s)
        for k in p.kids:
            draw(k, M2, T2)
    draw(root, np.eye(3), np.zeros(3))
    return img


def sheet(images, path, zoom=1):
    row = np.concatenate(images, 1)
    im = Image.fromarray((np.clip(row, 0, 1) * 255).astype(np.uint8))
    if zoom != 1:
        im = im.resize((int(im.width * zoom), int(im.height * zoom)), Image.NEAREST)
    im.save(path)
