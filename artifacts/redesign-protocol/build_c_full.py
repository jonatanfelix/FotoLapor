import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from figcraft_mcp_driver import FigCraftMCP

REPO = r'C:/Users/jonatan/Documents/FotoLapor-overnight'
DST = REPO + '/figcraft-mcp-test/FotoLapor-Editor-Redesign.figcraft'
OUT = REPO + '/artifacts/redesign-protocol'

EM, NAVY, MUT, CANVAS, BORD, SOFT, WHITE = '#0F7B5A', '#101828', '#475467', '#F5F8F6', '#E4E7EC', '#E8F5F0', '#FFFFFF'
RED_LT = '#F97066'

d = FigCraftMCP(REPO)
doc, _ = d.open(DST)
print('doc:', doc)

def node(parent, type_, x, y, w=None, h=None, fill=None, radius=None, name=None, text=None, size=None, weight=None):
    kw = {'parent': parent, 'x': x, 'y': y}
    if w: kw['width'] = w
    if h: kw['height'] = h
    if name: kw['name'] = name
    if text is not None: kw['text'] = text
    props = {}
    if fill: props['fill'] = fill
    if radius: props['cornerRadius'] = radius
    if size: props['fontSize'] = size
    if weight: props['fontWeight'] = weight
    if props: kw['props'] = props
    r = d.create(doc, type_, **kw)
    return r.get('id') if isinstance(r, dict) else None

def rect(p, x, y, w, h, fill, r=0, name=None):
    return node(p, 'rectangle', x, y, w, h, fill=fill, radius=r, name=name)

def txt(p, x, y, s, size=14, color=NAVY, weight=400, name=None):
    return node(p, 'text', x, y, fill=color, text=s, size=size, weight=weight, name=name)

def frame(x, name, fill):
    return node(None, 'frame', x, 0, 390, 844, fill=fill, name=name)

def header(p, title='Inspeksi Gedung'):
    txt(p, 20, 20, 'EDITOR TEMPLATE', 12, EM, 700)
    txt(p, 20, 42, title, 22, NAVY, 700)
    txt(p, 20, 76, 'Perubahan langsung terlihat di pratinjau.', 13, MUT)

def preview_card(p, y=104, selected=False):
    rect(p, 19, y-1, 352, 198, BORD, r=20)
    rect(p, 20, y, 350, 196, CANVAS, r=20)
    rect(p, 36, y+14, 318, 150, WHITE, r=8)
    txt(p, 50, y+26, 'LAPORAN KERJA', 13, NAVY, 700)
    rect(p, 50, y+48, 44, 4, EM, r=2)
    if selected:
        rect(p, 48, y+62, 322, 66, EM, r=8)
        rect(p, 54, y+68, 140, 54, SOFT, r=6)
        rect(p, 202, y+68, 140, 54, SOFT, r=6)
    else:
        rect(p, 50, y+62, 140, 54, SOFT, r=6)
        rect(p, 202, y+62, 140, 54, SOFT, r=6)
    rect(p, 50, y+136, 290, 7, BORD, r=3)
    rect(p, 232, y+8, 140, 26, SOFT, r=13)
    txt(p, 244, y+14, 'Pratinjau langsung', 11, EM, 700)

def chip_rail(p, y):
    chips = [('Judul', False), ('Foto', True), ('Tabel', False), ('Catatan', False)]
    x = 20
    for label, sel in chips:
        w = 86 if label != 'Catatan' else 104
        rect(p, x, y, w, 40, EM if sel else SOFT, r=20)
        txt(p, x+18, y+12, label, 14, WHITE if sel else NAVY, 600)
        x += w + 10

def bottom_actions(p):
    rect(p, 20, 756, 120, 52, SOFT, r=12)
    txt(p, 44, 772, 'Duplikat', 15, NAVY, 700)
    rect(p, 152, 756, 218, 52, EM, r=12)
    txt(p, 196, 772, 'Tambah Blok', 15, WHITE, 700)

# ---------- C2: block selected + A selection frame + floating toolbar ----------
C2 = frame(4320, 'EDITOR_C2 — Blok Terpilih (seleksi A)', WHITE)
header(C2)
preview_card(C2, 104, selected=True)
rect(C2, 80, 282, 230, 46, NAVY, r=23)
txt(C2, 98, 296, 'Pindah', 13, WHITE, 600)
txt(C2, 162, 296, 'Duplikat', 13, WHITE, 600)
txt(C2, 238, 296, 'Hapus', 13, RED_LT, 600)
chip_rail(C2, 344)
rect(C2, 19, 399, 352, 252, BORD, r=20)
rect(C2, 20, 400, 350, 250, CANVAS, r=20)
txt(C2, 36, 418, 'BLOK TERPILIH', 12, EM, 700)
txt(C2, 36, 438, 'Foto Sesudah', 17, NAVY, 700)
txt(C2, 36, 470, 'Kategori foto', 12, MUT)
rect(C2, 36, 490, 96, 38, SOFT, r=19); txt(C2, 52, 500, 'Sebelum', 13, MUT, 600)
rect(C2, 142, 490, 96, 38, EM, r=19); txt(C2, 162, 500, 'Sesudah', 13, WHITE, 700)
txt(C2, 36, 548, 'Jumlah kolom', 12, MUT)
txt(C2, 250, 546, '-  2  +', 16, NAVY, 700)
txt(C2, 36, 592, 'Kolom mengikuti lebar halaman. Maks. 4.', 12, MUT)
bottom_actions(C2)
print('C2', C2)

# ---------- C3: add-block bottom sheet ----------
C3 = frame(4760, 'EDITOR_C3 — Tambah Blok', WHITE)
header(C3)
preview_card(C3, 104, selected=False)
chip_rail(C3, 316)
rect(C3, 0, 430, 390, 414, WHITE, r=24)
rect(C3, 175, 442, 40, 5, BORD, r=2)
txt(C3, 20, 462, 'Tambah Blok', 18, NAVY, 700)
txt(C3, 20, 490, 'Pilih jenis blok untuk disisipkan setelah blok terpilih.', 13, MUT)
tiles = [('Judul & teks', 'Teks bebas'), ('Foto', 'Grid / sebelum-sesudah'), ('Tabel', 'Baris berulang'),
         ('Checklist', 'Centang / Ya-Tidak'), ('Catatan', 'Multibaris'), ('Pemisah', 'Garis halaman')]
for i, (t1, t2) in enumerate(tiles):
    col, row = i % 2, i // 2
    x, y = 20 + col * 180, 522 + row * 92
    rect(C3, x, y, 170, 80, CANVAS, r=16)
    txt(C3, x+14, y+14, t1, 15, NAVY, 700)
    txt(C3, x+14, y+40, t2, 12, MUT)
txt(C3, 20, 810, 'Batal', 14, MUT, 600)
print('C3', C3)

# ---------- C4: page manager ----------
C4 = frame(5200, 'EDITOR_C4 — Kelola Halaman', WHITE)
header(C4)
preview_card(C4, 104, selected=False)
txt(C4, 20, 312, 'HALAMAN TEMPLATE', 12, EM, 700)
pages = [('Halaman 1', 'Manual · Halaman 1 dari 2', True), ('Halaman 2', 'Manual · Konten tersembunyi saat kosong', False)]
for i, (t1, t2, act) in enumerate(pages):
    y = 338 + i * 74
    rect(C4, 20, y, 350, 64, EM if act else CANVAS, r=16)
    txt(C4, 36, y+10, t1, 15, WHITE if act else NAVY, 700)
    txt(C4, 36, y+34, t2, 12, WHITE if act else MUT)
    txt(C4, 330, y+20, '>', 16, WHITE if act else MUT, 700)
rect(C4, 20, 486, 350, 64, WHITE, r=16)
rect(C4, 20, 486, 350, 64, BORD, r=16)
txt(C4, 36, 496, 'Lanjutan otomatis', 15, MUT, 600)
txt(C4, 36, 520, 'Halaman hasil aliran konten, tidak bisa diedit langsung', 12, MUT)
rect(C4, 20, 566, 170, 48, SOFT, r=12)
txt(C4, 40, 582, 'Tambah halaman', 14, EM, 700)
rect(C4, 206, 566, 164, 48, WHITE, r=12)
txt(C4, 244, 582, 'Hapus halaman', 14, '#B42318', 700)
txt(C4, 20, 636, 'Perubahan urutan blok memakai pegangan di daftar blok. Halaman manual tidak hilang saat template dibuka ulang.', 12, MUT)
bottom_actions(C4)
print('C4', C4)

d.save(doc, DST)
for name, fid in [('C2', C2), ('C3', C3), ('C4', C4)]:
    png = d.screenshot(doc, [fid])
    open(f'{OUT}/editor-candidate-{name}.png', 'wb').write(png)
    print(name, 'png bytes', len(png))
d.close()
print('C-FULL DONE')
