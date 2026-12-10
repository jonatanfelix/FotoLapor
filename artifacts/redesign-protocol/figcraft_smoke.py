import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from figcraft_mcp_driver import FigCraftMCP

REPO = r'C:/Users/jonatan/Documents/FotoLapor-overnight'
SRC = REPO + '/artifacts/redesign-protocol/figcraft-smoke.figcraft'
PNG1 = REPO + '/artifacts/redesign-protocol/figcraft-smoke-1.png'
PNG2 = REPO + '/artifacts/redesign-protocol/figcraft-smoke-2.png'

d = FigCraftMCP(REPO)
doc, r = d.open(SRC)
print('doc id:', doc)
fr = d.create(doc, 'frame', name='Smoke Mobile 390', x=1200, y=0, width=390, height=844,
             props={'fill': '#F5F8F6'})
print('frame:', fr)
fid = fr.get('id') if isinstance(fr, dict) else None
tx = d.create(doc, 'text', parent=fid, x=20, y=24, text='Smoke OK — FigCraft MCP',
             props={'fontSize': 22, 'fill': '#101828'})
print('text:', tx)
tid = tx.get('id') if isinstance(tx, dict) else None
btn = d.create(doc, 'rectangle', parent=fid, x=20, y=80, width=200, height=48,
               props={'fill': '#0F7B5A', 'cornerRadius': 12})
print('rect:', btn)
png = d.screenshot(doc, [fid])
open(PNG1, 'wb').write(png)
print('png1 bytes:', len(png))
# Edit: change the text, re-render, verify change is visible in new render.
d.set(doc, [tid], {'characters': 'Edited OK — v2'})
png2 = d.screenshot(doc, [fid])
open(PNG2, 'wb').write(png2)
print('png2 bytes:', len(png2))
d.save(doc, SRC)
d.close()
print('SMOKE DONE')
