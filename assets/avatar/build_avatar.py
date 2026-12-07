"""Mirjalol 2.0 stilizatsiyalangan 3D avatarini yasaydi (mirjalol_avatar.glb).

Ishga tushirish:  pip install numpy pygltflib && python build_avatar.py
Natija: bosh + bo'yin + yelkalar, nurli ko'zlar va og'iz. Morph target'lar (ARKit nomlari):
  Eyes : eyeBlinkLeft, eyeBlinkRight, eyeSquintLeft, eyeSquintRight
  Mouth: jawOpen, mouthSmileLeft, mouthSmileRight
  Brows: browInnerUp
Ilova bu nomlarni topib, kutish / tinglash / o'ylash / gapirish holatlarini o'ynaydi.
"""
import sys
from pathlib import Path

import numpy as np
import pygltflib as g

# ---------- geometriya yordamchilari ----------

def ellipsoid(center, radii, seg=48, rings=32):
    cx, cy, cz = center
    rx, ry, rz = radii
    verts, norms, idx = [], [], []
    for i in range(rings + 1):
        th = np.pi * i / rings
        for j in range(seg + 1):
            ph = 2 * np.pi * j / seg
            n = np.array([np.sin(th) * np.sin(ph), np.cos(th), np.sin(th) * np.cos(ph)])
            verts.append([cx + rx * n[0], cy + ry * n[1], cz + rz * n[2]])
            nn = n / np.array([rx, ry, rz])
            norms.append(nn / np.linalg.norm(nn))
    for i in range(rings):
        for j in range(seg):
            a = i * (seg + 1) + j
            b = a + seg + 1
            idx += [a, b, a + 1, a + 1, b, b + 1]
    return np.array(verts, np.float32), np.array(norms, np.float32), np.array(idx, np.uint32)


def cylinder(center, radius, height, seg=48, rz=None):
    cx, cy, cz = center
    rz = rz or radius
    verts, norms, idx = [], [], []
    for k, y in enumerate([cy - height / 2, cy + height / 2]):
        for j in range(seg + 1):
            ph = 2 * np.pi * j / seg
            verts.append([cx + radius * np.sin(ph), y, cz + rz * np.cos(ph)])
            norms.append([np.sin(ph), 0, np.cos(ph)])
    for j in range(seg):
        a, b = j, j + seg + 1
        idx += [a, b, a + 1, a + 1, b, b + 1]
    return np.array(verts, np.float32), np.array(norms, np.float32), np.array(idx, np.uint32)


def torus(center, R, r, seg=96, tube=16, tilt=0.0):
    verts, norms, idx = [], [], []
    ct, st = np.cos(tilt), np.sin(tilt)
    for i in range(seg + 1):
        u = 2 * np.pi * i / seg
        for j in range(tube + 1):
            v = 2 * np.pi * j / tube
            n = np.array([np.cos(v) * np.sin(u), np.sin(v), np.cos(v) * np.cos(u)])
            p = np.array([(R + r * np.cos(v)) * np.sin(u), r * np.sin(v), (R + r * np.cos(v)) * np.cos(u)])
            # x o'qi atrofida egish
            rot = lambda q: np.array([q[0], q[1] * ct - q[2] * st, q[1] * st + q[2] * ct])  # noqa: E731
            verts.append(rot(p) + center)
            norms.append(rot(n))
    for i in range(seg):
        for j in range(tube):
            a = i * (tube + 1) + j
            b = a + tube + 1
            idx += [a, b, a + 1, a + 1, b, b + 1]
    return np.array(verts, np.float32), np.array(norms, np.float32), np.array(idx, np.uint32)


def merge(*parts):
    vs, ns, ids, off = [], [], [], 0
    for v, n, i in parts:
        vs.append(v); ns.append(n); ids.append(i + off); off += len(v)
    return np.concatenate(vs), np.concatenate(ns), np.concatenate(ids)


def squash_y(verts, center_y, factor, mask=None):
    d = np.zeros_like(verts)
    m = np.ones(len(verts), bool) if mask is None else mask
    d[m, 1] = (verts[m, 1] - center_y) * (factor - 1)
    return d

# ---------- avatar qismlari (metrlarda, bosh markazi y=0.30) ----------

HEAD_C = (0.0, 0.30, 0.0)


def chin_taper(part):
    """Boshning pastki yarmini toraytirib, iyak shaklini beradi."""
    v, n, i = part
    v = v.copy()
    t = np.clip((HEAD_C[1] - v[:, 1]) / 0.128, 0, 1)
    k = 1 - 0.32 * t ** 1.6
    v[:, 0] *= k
    v[:, 2] = (v[:, 2] - 0.01) * (1 - 0.12 * t) + 0.01
    return v, n, i


def along_x(part, cx):
    """Y o'qidagi silindrni X o'qiga yotqizadi (quloq modullari uchun)."""
    v, n, i = part
    c = np.array([cx, HEAD_C[1], 0.0])
    q = v - c
    v2 = np.stack([q[:, 1], -q[:, 0], q[:, 2]], 1) + c
    n2 = np.stack([n[:, 1], -n[:, 0], n[:, 2]], 1)
    return v2.astype(np.float32), n2.astype(np.float32), i


head = merge(
    chin_taper(ellipsoid(HEAD_C, (0.098, 0.130, 0.110), 64, 48)),
    along_x(cylinder((-0.100, 0.30, 0.0), 0.026, 0.030), -0.100),   # quloq modullari
    along_x(cylinder((0.100, 0.30, 0.0), 0.026, 0.030), 0.100),
)
visor = ellipsoid((0.0, 0.316, 0.054), (0.088, 0.028, 0.056), 64, 32)  # qora shisha vizor
body = merge(
    cylinder((0.0, 0.150, 0.0), 0.036, 0.11),                        # bo'yin
    ellipsoid((0.0, 0.045, 0.0), (0.185, 0.072, 0.095), 64, 32),     # yelka/ko'krak
)

# Ko'zlar: alohida ellipsoidlar, ko'z qisish = y bo'yicha siqish
EYE_Y, EYE_Z = 0.317, 0.106
eyeL = ellipsoid((-0.037, EYE_Y, EYE_Z - 0.003), (0.027, 0.0105, 0.006), 32, 16)
eyeR = ellipsoid((0.037, EYE_Y, EYE_Z - 0.003), (0.027, 0.0105, 0.006), 32, 16)
eyes = merge(eyeL, eyeR)
ev = eyes[0]
left = ev[:, 0] < 0
blinkL = squash_y(ev, EYE_Y, 0.08, left)
blinkR = squash_y(ev, EYE_Y, 0.08, ~left)
squintL = squash_y(ev, EYE_Y, 0.55, left)
squintR = squash_y(ev, EYE_Y, 0.55, ~left)

# Og'iz: nurli tirqish. jawOpen = ochilish (balandlik x6, biroz pastga)
MOUTH_Y, MOUTH_Z = 0.228, 0.088
mouth = ellipsoid((0.0, MOUTH_Y, MOUTH_Z), (0.024, 0.0025, 0.008), 32, 16)
mv = mouth[0]
jaw = squash_y(mv, MOUTH_Y, 5.0)
jaw[:, 1] -= 0.006
jaw[:, 0] -= mv[:, 0] * 0.15
smileL = np.zeros_like(mv); smileR = np.zeros_like(mv)
for d, side in ((smileL, mv[:, 0] < 0), (smileR, mv[:, 0] > 0)):
    d[side, 1] = (np.abs(mv[side, 0]) / 0.024) ** 2 * 0.006

# Qoshlar: nurli chiziqlar; browInnerUp = ichki uchlarini ko'tarish
brows = merge(
    ellipsoid((-0.038, 0.352, 0.094), (0.022, 0.0022, 0.006), 24, 12),
    ellipsoid((0.038, 0.352, 0.094), (0.022, 0.0022, 0.006), 24, 12),
)
bv = brows[0]
browUp = np.zeros_like(bv)
browUp[:, 1] = np.clip(1 - np.abs(bv[:, 0]) / 0.066, 0, 1) * 0.010

# Aksent: peshona halqasi va ko'krakdagi yadro
ring = merge(
    along_x(torus(np.array([0.0, HEAD_C[1], 0.0]), 0.027, 0.0028), 0.0),   # quloq halqalari (x o'qida)
)
rv, rn, ri = ring
ringL = (rv + np.array([-0.116, 0.0, 0.0], np.float32), rn, ri)
ringR = (rv + np.array([0.116, 0.0, 0.0], np.float32), rn, ri)
ring = merge(ringL, ringR)
core = ellipsoid((0.0, 0.080, 0.088), (0.011, 0.011, 0.004), 32, 16)

# ---------- glTF yozish ----------

class Builder:
    def __init__(self):
        self.blob = bytearray()
        self.gltf = g.GLTF2(asset=g.Asset(generator="Mirjalol build_avatar.py", version="2.0"))
        self.gltf.scenes = [g.Scene(nodes=[])]
        self.gltf.scene = 0

    def _view(self, data: bytes, target):
        while len(self.blob) % 4:
            self.blob.append(0)
        off = len(self.blob)
        self.blob += data
        self.gltf.bufferViews.append(g.BufferView(buffer=0, byteOffset=off, byteLength=len(data), target=target))
        return len(self.gltf.bufferViews) - 1

    def _acc(self, arr, kind, target, minmax=False):
        view = self._view(arr.tobytes(), target)
        ctype = g.UNSIGNED_INT if arr.dtype == np.uint32 else g.FLOAT
        acc = g.Accessor(bufferView=view, componentType=ctype, count=len(arr), type=kind)
        if minmax:
            acc.min = arr.min(axis=0).tolist(); acc.max = arr.max(axis=0).tolist()
        self.gltf.accessors.append(acc)
        return len(self.gltf.accessors) - 1

    def material(self, name, color, metallic=0.1, rough=0.5, emissive=None, strength=1.0):
        m = g.Material(name=name, pbrMetallicRoughness=g.PbrMetallicRoughness(
            baseColorFactor=list(color) + [1.0], metallicFactor=metallic, roughnessFactor=rough))
        if emissive:
            m.emissiveFactor = list(emissive)
            if strength != 1.0:
                m.extensions = {"KHR_materials_emissive_strength": {"emissiveStrength": strength}}
                if "KHR_materials_emissive_strength" not in self.gltf.extensionsUsed:
                    self.gltf.extensionsUsed.append("KHR_materials_emissive_strength")
        self.gltf.materials.append(m)
        return len(self.gltf.materials) - 1

    def mesh(self, name, part, material, morphs=None):
        v, n, i = part
        attrs = g.Attributes(POSITION=self._acc(v, g.VEC3, g.ARRAY_BUFFER, True),
                             NORMAL=self._acc(n, g.VEC3, g.ARRAY_BUFFER))
        prim = g.Primitive(attributes=attrs, indices=self._acc(i, g.SCALAR, g.ELEMENT_ARRAY_BUFFER), material=material)
        mesh = g.Mesh(name=name, primitives=[prim])
        if morphs:
            prim.targets = [{"POSITION": self._acc(d.astype(np.float32), g.VEC3, g.ARRAY_BUFFER, True)} for d in morphs.values()]
            mesh.weights = [0.0] * len(morphs)
            mesh.extras = {"targetNames": list(morphs.keys())}
        self.gltf.meshes.append(mesh)
        self.gltf.nodes.append(g.Node(name=name, mesh=len(self.gltf.meshes) - 1))
        self.gltf.scenes[0].nodes.append(len(self.gltf.nodes) - 1)

    def save(self, path):
        self.gltf.buffers = [g.Buffer(byteLength=len(self.blob))]
        self.gltf.set_binary_blob(bytes(self.blob))
        self.gltf.save_binary(str(path))


def main(out: Path):
    b = Builder()
    shell = b.material("Shell", (0.09, 0.11, 0.26), metallic=0.35, rough=0.32)
    dark = b.material("Body", (0.05, 0.06, 0.14), metallic=0.3, rough=0.45)
    glass = b.material("Visor", (0.01, 0.01, 0.03), metallic=0.0, rough=0.08)
    cyan = b.material("GlowCyan", (0.20, 0.70, 1.0), emissive=(0.20, 0.70, 1.0), strength=1.6)
    violet = b.material("GlowViolet", (0.49, 0.30, 1.0), emissive=(0.49, 0.30, 1.0), strength=1.6)

    b.mesh("Head", head, shell)
    b.mesh("Visor", visor, glass)
    b.mesh("Body", body, dark)
    b.mesh("Eyes", eyes, cyan, {"eyeBlinkLeft": blinkL, "eyeBlinkRight": blinkR,
                                "eyeSquintLeft": squintL, "eyeSquintRight": squintR})
    b.mesh("Mouth", mouth, violet, {"jawOpen": jaw, "mouthSmileLeft": smileL, "mouthSmileRight": smileR})
    b.mesh("Brows", brows, cyan, {"browInnerUp": browUp})
    b.mesh("Ring", ring, violet)
    b.mesh("Core", core, violet)
    b.save(out)
    print(f"{out} ({out.stat().st_size // 1024} KB)")


if __name__ == "__main__":
    main(Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("mirjalol_avatar.glb"))
