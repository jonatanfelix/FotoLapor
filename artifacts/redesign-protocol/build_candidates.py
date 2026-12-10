import os, sys, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from figcraft_mcp_driver import FigCraftMCP

REPO = r'C:/Users/jonatan/Documents/FotoLapor-overnight'
BASE = REPO + '/figcraft-mcp-test/home-c-revision/FotoLapor-Full-App-Redesign-HOME-C-Revision.figcraft'
DST = REPO + '/figcraft-mcp-test/FotoLapor-Editor-Redesign.figcraft'
OUT = REPO + '/artifacts/redesign-protocol'
shutil.copy(BASE, DST)

EM, NAVY, MUT, CANVAS, BORD, SOFT, WHITE = '#0F7B5A', '#101828', '#475467', '#F5F8F6', '#E4E7EC', '#E8F5F0', '#FFFFFF'
RED_LT = '#F97066'; GREY_LT = '#98A2B3'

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

def page_mini(p, x, y, w, h):
    rect(p, x, y, w, h, WHITE, r=6)
    txt(p, x+14, y+12, 'LAPORAN KERJA', 13, NAVY, 700)
    rect(p, x+14, y+36, 44, 4, EM, r=2)
    for i in range(2):
        for j in range(2):
            rect(p, x+14+j*(w/2-19), y+52+i*78, w/2-26, 68, SOFT, r=6)
    for i in range(3):
        rect(p, x+14, y+52+164+i*14, w-28-(i*22), 7, BORD, r=3)

# ---------- Candidate A: Canvas-first (dark stage, rising sheet) ----------
A = frame(3000, 'EDITOR_A — Canvas First', NAVY)
txt(A, 20, 26, '<', 22, WHITE, 700)
txt(A, 118, 30, 'Edit Template', 17, WHITE, 700)
rect(A, 304, 24, 66, 36, EM, r=18)
txt(A, 316, 32, 'Selesai', 13, WHITE, 700)
txt(A, 20, 78, 'Urung', 12, GREY_LT)
txt(A, 64, 78, 'Ulang', 12, GREY_LT)
page_mini(A, 35, 112, 320, 420)
# selection frame around first photo row: emerald plate, then redraw photos inset
rect(A, 47, 160, 296, 80, EM, r=8)
rect(A, 53, 166, 140, 68, SOFT, r=6)
rect(A, 201, 166, 136, 68, SOFT, r=6)
# floating contextual toolbar (dark pill reads on white page)
rect(A, 80, 466, 230, 46, NAVY, r=23)
txt(A, 98, 480, 'Pindah', 13, WHITE, 600)
txt(A, 162, 480, 'Duplikat', 13, WHITE, 600)
txt(A, 238, 480, 'Hapus', 13, RED_LT, 600)
txt(A, 112, 538, 'Halaman 1 dari 2  ·  Manual', 12, GREY_LT)
# rising properties sheet
rect(A, 0, 576, 390, 268, WHITE, r=24)
rect(A, 175, 588, 40, 5, BORD, r=2)
txt(A, 20, 606, 'Properti elemen', 18, NAVY, 700)
txt(A, 20, 634, 'BLOK TERPILIH', 11, EM, 700)
txt(A, 20, 652, 'Foto Sesudah', 15, NAVY, 600)
rect(A, 20, 682, 350, 1, BORD)
txt(A, 20, 696, 'Kolom foto', 12, MUT)
txt(A, 300, 694, '-  2  +', 15, NAVY, 700)
rect(A, 20, 736, 170, 48, SOFT, r=12)
txt(A, 44, 750, 'Duplikat blok', 14, EM, 700)
rect(A, 206, 736, 164, 48, EM, r=12)
txt(A, 238, 750, 'Tambah Blok', 14, WHITE, 700)
print('A frame', A)

# ---------- Candidate B: Inspector-first (segmented, dense) ----------
B = frame(3440, 'EDITOR_B — Inspector First', CANVAS)
rect(B, 0, 0, 390, 64, WHITE)
txt(B, 20, 20, '<', 22, NAVY, 700)
txt(B, 52, 22, 'Editor Template', 18, NAVY, 700)
txt(B, 318, 24, 'Selesai', 15, EM, 700)
rect(B, 20, 80, 350, 44, SOFT, r=12)
rect(B, 24, 84, 112, 36, WHITE, r=9)
txt(B, 44, 94, 'Outline', 14, NAVY, 700)
txt(B, 158, 94, 'Properti', 14, MUT, 600)
txt(B, 272, 94, 'Pratinjau', 14, MUT, 600)
rows = [('Judul & teks', 'Teks · selalu tampil'), ('Foto Sesudah', 'Grid 2 kolom · 6 foto'),
        ('Tabel progres', '4 kolom · header tampil'), ('Catatan', 'Multibaris · border')]
for i, (t1, t2) in enumerate(rows):
    y = 140 + i * 68
    rect(B, 20, y, 350, 58, WHITE, r=16)
    txt(B, 34, y+20, '=', 16, MUT, 700)
    txt(B, 58, y+8, t1, 15, NAVY, 600)
    txt(B, 58, y+32, t2, 12, MUT)
    txt(B, 348, y+18, '>', 16, MUT, 700)
txt(B, 20, 424, 'PROPERTI BLOK TERPILIH', 12, EM, 700)
rect(B, 20, 450, 350, 58, WHITE, r=16)
txt(B, 36, 460, 'Kategori foto', 12, MUT)
rect(B, 198, 462, 78, 34, SOFT, r=17); txt(B, 210, 470, 'Sebelum', 12, MUT, 600)
rect(B, 282, 462, 72, 34, EM, r=17); txt(B, 294, 470, 'Sesudah', 12, WHITE, 700)
rect(B, 20, 520, 350, 58, WHITE, r=16)
txt(B, 36, 530, 'Jumlah kolom', 12, MUT)
txt(B, 300, 534, '-  2  +', 16, NAVY, 700)
rect(B, 20, 590, 350, 58, WHITE, r=16)
txt(B, 36, 606, 'Header tabel tampil', 14, NAVY, 600)
rect(B, 310, 606, 44, 26, EM, r=13)
rect(B, 0, 752, 390, 92, WHITE)
rect(B, 20, 768, 190, 52, EM, r=12)
txt(B, 48, 786, 'Simpan template', 14, WHITE, 700)
txt(B, 238, 784, 'Urung', 14, MUT, 600)
txt(B, 304, 784, 'Ulang', 14, MUT, 600)
print('B frame', B)

# ---------- Candidate C: Flow-first (sticky preview, inline editing) ----------
C = frame(3880, 'EDITOR_C — Flow First', WHITE)
txt(C, 20, 20, 'EDITOR TEMPLATE', 12, EM, 700)
txt(C, 20, 42, 'Inspeksi Gedung', 22, NAVY, 700)
txt(C, 20, 76, 'Perubahan langsung terlihat di pratinjau.', 13, MUT)
# preview card: border plate + canvas fill + small white page inside
rect(C, 19, 103, 352, 198, BORD, r=20)
rect(C, 20, 104, 350, 196, CANVAS, r=20)
rect(C, 36, 118, 318, 150, WHITE, r=8)
txt(C, 50, 130, 'LAPORAN KERJA', 13, NAVY, 700)
rect(C, 50, 152, 44, 4, EM, r=2)
rect(C, 50, 166, 140, 62, SOFT, r=6)
rect(C, 202, 166, 140, 62, SOFT, r=6)
rect(C, 50, 240, 290, 7, BORD, r=3)
rect(C, 232, 112, 140, 26, SOFT, r=13)
txt(C, 244, 118, 'Pratinjau langsung', 11, EM, 700)
# block chip rail
chips = [('Judul', True), ('Foto', False), ('Tabel', False), ('Catatan', False)]
x = 20
for label, sel in chips:
    w = 86 if label != 'Catatan' else 104
    rect(C, x, 316, w, 40, EM if sel else SOFT, r=20)
    txt(C, x+18, 328, label, 14, WHITE if sel else NAVY, 600)
    x += w + 10
# expanded selected block card
rect(C, 19, 371, 352, 252, BORD, r=20)
rect(C, 20, 372, 350, 250, CANVAS, r=20)
txt(C, 36, 390, 'BLOK TERPILIH', 12, EM, 700)
txt(C, 36, 410, 'Judul & teks', 17, NAVY, 700)
rect(C, 36, 446, 318, 52, WHITE, r=12)
txt(C, 50, 462, 'Judul laporan diisi petugas', 14, MUT)
txt(C, 36, 514, 'Tampilkan di setiap halaman', 14, NAVY, 600)
rect(C, 302, 512, 44, 26, EM, r=13)
rect(C, 322, 516, 18, 18, WHITE, r=9)
txt(C, 36, 550, 'Urutan blok', 12, MUT)
txt(C, 36, 570, '1 dari 4', 14, NAVY, 600)
txt(C, 270, 568, 'Naik  Turun', 13, EM, 700)
txt(C, 36, 600, 'Geser pegangan blok untuk memindah urutan.', 12, MUT)
# sticky bottom actions
rect(C, 20, 756, 120, 52, SOFT, r=12)
txt(C, 44, 772, 'Duplikat', 15, NAVY, 700)
rect(C, 152, 756, 218, 52, EM, r=12)
txt(C, 196, 772, 'Tambah Blok', 15, WHITE, 700)
print('C frame', C)

d.save(doc, DST)
for name, fid in [('A', A), ('B', B), ('C', C)]:
    png = d.screenshot(doc, [fid])
    open(f'{OUT}/editor-candidate-{name}.png', 'wb').write(png)
    print(name, 'png bytes', len(png))
d.close()
print('CANDIDATES DONE')
