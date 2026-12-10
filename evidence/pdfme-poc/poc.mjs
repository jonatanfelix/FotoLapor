import fs from 'node:fs';
import { generate } from '@pdfme/generator';
import { text, image, table } from '@pdfme/schemas';

const font = { NotoSans: { data: fs.readFileSync('C:/Windows/Fonts/segoeui.ttf').toString('base64'), fallback: true } };
const imageData = ['a','b','c'].map(n => fs.readFileSync(`img-${n}.jpg`).toString('base64'));
const template = {
  basePdf: { width: 210, height: 297, padding: [10,10,10,10] },
  schemas: [[
    { name: 'title', type: 'text', position: { x: 10, y: 10 }, width: 190, height: 16, fontSize: 22, fontName: 'NotoSans', color: '#0b3b2e' },
    { name: 'meta', type: 'text', position: { x: 10, y: 28 }, width: 190, height: 24, fontSize: 9, fontName: 'NotoSans' },
    { name: 'table', type: 'table', position: { x: 10, y: 58 }, width: 190, height: 60, fontName: 'NotoSans',
      showHead: true, head: ['Kriteria','Status'], headWidthPercentages: [50,50], columnStyles: { 0: { alignment: 'left' }, 1: { alignment: 'left' } },
      tableStyles: { borderColor: '#cccccc', borderWidth: 0.2 },
      headStyles: { backgroundColor: '#0b3b2e', textColor: '#ffffff', fontSize: 8 },
      bodyStyles: { fontSize: 8, textColor: '#222222', alternateBackgroundColor: '#f5f5f5' },
      content: '[["Kebersihan","Baik"],["Keamanan","Baik"],["Kondisi Rak","Baik"]]', fontSize: 8 },
    { name: 'img1', type: 'image', position: { x: 10, y: 130 }, width: 60, height: 45 },
    { name: 'img2', type: 'image', position: { x: 75, y: 130 }, width: 60, height: 45 },
    { name: 'img3', type: 'image', position: { x: 140, y: 130 }, width: 60, height: 45 },
    { name: 'footer', type: 'text', position: { x: 10, y: 285 }, width: 190, height: 8, fontSize: 8, fontName: 'NotoSans', color: '#666666' },
  ]],
};
const inputs = [{
  title: 'LAPORAN INSPEKSI GUDANG (POC pdfme)',
  meta: 'Petugas: Budi Santoso\nTanggal: 2026-11-18\nLokasi: Gudang A, Palembang',
  table: '[["Kebersihan","Baik"],["Keamanan","Baik"],["Kondisi Rak","Baik"]]',
  img1: imageData[0], img2: imageData[1], img3: imageData[2],
  footer: 'Generated with FotoLapor — POC pdfme (bukan produk)',
}];
const start = process.hrtime.bigint();
const pdf = await generate({ template, inputs, plugins: { text, image, table }, options: { font } });
const ms = Number(process.hrtime.bigint() - start) / 1e6;
fs.writeFileSync('poc.pdf', Buffer.from(pdf));
console.log(JSON.stringify({ milliseconds: Math.round(ms), bytes: pdf.length, pages: 1 }));
