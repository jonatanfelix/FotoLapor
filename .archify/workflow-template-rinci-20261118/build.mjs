import fs from 'node:fs';
const dir='.archify/workflow-template-rinci-20261118';
const flows=[];
function add(id,title,description,rows,arrows,notes=[]){
 const nodes=rows.trim().split('\n').map(l=>{const [id,slot,label,sublabel]=l.split('|');return {id,col:+slot[0],lane:'lane'+slot[1],type:id.startsWith('q')?'security':'frontend',...(id.startsWith('q')?{icon:'decision'}:{}),label,...(sublabel?{sublabel}:{})}});
 const edges=arrows.trim().split('\n').map(l=>{const [from,to,label,role]=l.split('|');return {from,to,...(label?{label}:{}),...(role?{role,variant:role==='return'?'dashed':role==='error'?'security':'default'}:{})}});
 const roots=nodes.filter(n=>!edges.some(e=>e.to===n.id)).map(n=>n.id);
 const ends=nodes.filter(n=>!edges.some(e=>e.from===n.id)).map(n=>n.id);
 if(roots.length!==1 || !ends.length) throw Error(id+' roots or ends');
 function visit(r,reverse=false){const seen=new Set([r]);for(const i of seen)for(const e of edges)if((reverse?e.to:e.from)===i)seen.add(reverse?e.from:e.to);return seen;}
 if(visit(roots[0]).size!==nodes.length || !nodes.every(n=>ends.some(end=>visit(end,true).has(n.id))))throw Error(id+' disconnected or dead end');
 const lanes=[...new Set(nodes.map(n=>n.lane))].sort().map((id)=>({id,label:['Pilihan awal','Alur utama','Alternatif','Pemulihan','Cabang tambahan','Keluar'][+id.at(-1)]}));
 const quality=['01','09','13'].includes(id)?'standard':'showcase';
 const candidate={schema_version:2,diagram_type:'workflow',meta:{title:`${id} · ${title}`,output:`${dir}/${id}.html`,quality_profile:quality},lanes,nodes,edges,semanticChecks:{allowedRoots:roots,allowedTerminals:ends,requiredPaths:ends.map(to=>({from:roots[0],to}))},cards:[{dot:'emerald',title:'Cara membaca jalur',items:[description,...notes]}]};
 fs.writeFileSync(`${dir}/${id}.json`,JSON.stringify(candidate,null,2));flows.push({id,title,description,notes});
}
add('00','Masuk dan pilih jalur','Masuk dari Template → Buat template. Semua pilihan masih draft.',`
start|01|Buat template
qpath|11|Mulai dari mana?
ready|21|01 · Pilih preset
blank|22|07 · Mulai kosong
exit|23|Kembali ke galeri`, `
start|qpath
qpath|ready|Siap pakai|branch
qpath|blank|Kosong|branch
qpath|exit|Batal|branch`, ['Tidak perlu proyek saat mendesain template. DOCX tetap jalur impor terpisah. Kuota diperiksa saat menyimpan identitas baru, bukan saat melihat contoh.']);
add('01','Pilih dan bandingkan preset','Satu pilihan ditetapkan oleh pengguna, bukan ditebak aplikasi.',`
start|01|Galeri desain siap pakai
qneed|11|Kebutuhan laporan?
a|20|02 · Foto Saja
b|21|03 · Sebelum–Sesudah
c|22|04 · Editorial
d|23|05 · Grid
e|24|06 · Ringkas
qmatch|31|Cocok setelah preview?
blank|32|07 · Mulai kosong
edit|41|08 · Edit salinan`, `
start|qneed
qneed|a|Foto saja|branch
qneed|b|Bandingkan|branch
qneed|c|Satu sorotan|branch
qneed|d|Semua setara|branch
qneed|e|Ringkasan|branch
a|qmatch
b|qmatch
c|qmatch
d|qmatch
e|qmatch
qmatch|edit|Pakai desain
qmatch|qneed|Bandingkan lagi|return
qmatch|blank|Tak ada yang cocok|branch`, ['02–06 merinci konfigurasi masing-masing sebelum masuk 08. Preview contoh tidak membuat laporan atau menyimpan template.']);
add('02','A · Foto Saja','Preset untuk dokumentasi murni tanpa metadata, judul atau caption tercetak.',`
start|01|Foto Saja
qcount|11|Jatah foto per baris?
wide|21|Satu kolom
split|22|Pilih 2–3 kolom
qcrop|31|Foto boleh dipotong?
fit|41|Muat utuh
fill|42|Isi bingkai
edit|51|08 · Edit draft`, `
start|qcount
qcount|wide|Detail besar
qcount|split|Lebih padat|branch
wide|qcrop
split|qcrop
qcrop|fit|Tidak
qcrop|fill|Ya|branch
fit|edit
fill|edit`, ['Draft: grid berulang, tanpa metadata/caption; footer sistem tetap. Saat dipakai, 0 foto masuk pemeriksaan laporan (14), bukan alasan menolak penyimpanan template. Foto tambahan mengikuti urutan laporan dan lanjut halaman.']);
add('03','B · Sebelum–Sesudah','Tentukan sumber kedua kelompok; jangan pertukarkan kategori untuk mengisi slot kosong.',`
start|01|Sebelum–Sesudah
qtype|11|Jumlah foto per sisi?
pair|21|Satu pasangan
lists|22|Dua kelompok berulang
qempty|31|Wajib lengkap?
hold|41|Tahan ekspor bila kosong
mark|42|Tampilkan Belum ada foto
edit|51|08 · Edit draft`, `
start|qtype
qtype|pair|Satu pasang
qtype|lists|Banyak|branch
pair|qempty
lists|qempty
qempty|hold|Ya
qempty|mark|Tidak|branch
hold|edit
mark|edit`, ['Sumber: Sebelum dan Sesudah. Jika ada beberapa pasangan, pilih pasangan eksplisit atau pakai dua kelompok berulang; jangan memasangkan otomatis berdasarkan urutan. Kebijakan kosong dibawa ke 14.']);
add('04','C · Editorial','Atur foto utama dan perlakuan terhadap galeri tambahan secara terpisah.',`
start|01|Editorial
qhero|11|Sumber foto utama?
first|21|Foto pertama terurut
category|22|Foto pertama kategori
qrest|31|Cetak foto lainnya?
list|41|Galeri foto berulang
none|42|Hanya foto utama
edit|51|08 · Edit draft`, `
start|qhero
qhero|first|Semua foto
qhero|category|Kategori|branch
first|qrest
category|qrest
qrest|list|Ya
qrest|none|Tidak|branch
list|edit
none|edit`, ['Galeri mengecualikan foto utama agar tidak tercetak dua kali. Kalau kategori utama kosong, jangan ambil dari kategori lain; pakai placeholder atau tandai wajib di 14. Catatan dan metadata bisa disembunyikan via 09.']);
add('05','D · Grid','Banyak foto setara: pilih kepadatan dan sumber, bukan susun satu per satu.',`
start|01|Grid
qsource|11|Foto dari mana?
allx|21|Semua foto
parts|22|Kelompok pilihan
qcaption|31|Cetak caption?
show|41|Foto + caption
hide|42|Foto tanpa caption
edit|51|08 · Edit draft`, `
start|qsource
qsource|allx|Semua
qsource|parts|Pilih kategori|branch
allx|qcaption
parts|qcaption
qcaption|show|Ya
qcaption|hide|Tidak|branch
show|edit
hide|edit`, ['Pilih 2–3 kolom, urutan dalam laporan dan kebijakan crop. Caption kosong tidak memakan ruang; caption panjang ikut aturan layout. Halaman tambahan dibuat otomatis tanpa menggandakan foto.']);
add('06','E · Ringkas','Pilih informasi yang dicetak; foto bukan syarat bawaan.',`
start|01|Ringkas
fields|11|Pilih kolom dan catatan
qpic|21|Perlu foto pendukung?
list|31|Pilih sumber foto
none|32|Tanpa bagian foto
qempty|41|Ada isi cetak?
edit|51|08 · Edit draft
fix|43|Tambah isi atau foto`, `
start|fields
fields|qpic
qpic|list|Ya
qpic|none|Tidak|branch
list|qempty
none|qempty
qempty|edit|Ya
qempty|fix|Belum|error
fix|fields|Atur isi|return`, ['Kolom awal bisa dihapus, disembunyikan atau ditambah. Bagian foto kosong tidak menghasilkan halaman kosong. Jika tidak membutuhkan metadata dan hanya ingin daftar foto, 02 lebih langsung.']);
add('07','Mulai kosong dan tambah elemen','Halaman benar-benar kosong selain footer sistem. Tidak ada kewajiban menambahkan judul, petugas atau lokasi.',`
start|01|Halaman kosong
qwhat|11|Mau menambah apa?
text|20|10 · Teks tetap
field|21|09 · Kolom dinamis
photo|22|10 · Satu foto
repeat|23|10 · Foto berulang
shape|24|10 · Bentuk
edit|41|08 · Edit draft
exit|35|00 · Pilih cara mulai`, `
start|qwhat
qwhat|text|Teks tetap|branch
qwhat|field|Nilai berubah|branch
qwhat|photo|Satu foto|branch
qwhat|repeat|Banyak foto|branch
qwhat|shape|Dekorasi|branch
qwhat|exit|Batal kosong|branch
text|edit
field|edit
photo|edit
repeat|edit
shape|edit`, ['Tambah lagi dari 08. Batal saat mengatur elemen baru → tidak menambahkan elemen; kembali ke draft. Draft kosong boleh dilanjutkan tetapi tidak bisa disimpan sebagai template siap pakai.']);
add('08','Editor dan perubahan yang belum disimpan','Semua jalur mengedit model draft yang sama; jangan mengganti layout atau membuang edit diam-diam.',`
start|01|Draft template
qaction|11|Mau melakukan apa?
fields|20|09 · Isi / kolom
element|21|10 · Tata elemen
look|22|11 · Gaya / nama
tryx|23|12 · Coba Isi
save|24|13 · Periksa & simpan
qback|31|Ada edit belum disimpan?
back|41|Kembali tanpa simpan
keep|42|Kembali ke draft`, `
start|qaction
qaction|fields|Atur isi|branch
qaction|element|Edit kanvas|branch
qaction|look|Palet / nama|branch
qaction|tryx|Uji contoh|branch
qaction|save|Simpan|branch
qaction|qback|Keluar|branch
qback|back|Tidak / buang
qback|keep|Lanjut edit|return
qback|save|Simpan dulu|branch`, ['09–12 kembali ke draft yang sama. Undo hanya mengubah draft. Keluar tanpa simpan saat draft sudah berubah harus lewat konfirmasi; pilihan Buang tidak menghapus template tersimpan sebelumnya.']);
add('09','Isi dokumen dan kolom sendiri','Pisahkan apa yang dicetak dari data yang dikumpulkan saat membuat laporan.',`
start|01|Atur isi
qaction|11|Ubah apa?
show|20|Tampil / sembunyi
newx|21|Buat / ubah kolom
remove|22|Hapus blok dari desain
qvalid|31|Nama dan tipe valid?
fix|33|Koreksi di kolom
edit|41|08 · Kembali ke draft`, `
start|qaction
qaction|show|Kolom standar|branch
qaction|newx|Kolom sendiri|branch
qaction|remove|Hapus elemen|branch
show|edit
remove|edit
newx|qvalid
qvalid|edit|Valid
qvalid|fix|Tidak|error
fix|newx|Perbaiki|return`, ['Jenis contoh: teks, angka, tanggal, ya/tidak; tentukan wajib/opsional, label, dan posisi. Field punya identitas stabil; rename label tidak memindah isi laporan. Perubahan tipe yang tidak kompatibel dibuat sebagai field baru, bukan menimpa nilai lama.', 'Sembunyikan judul/petugas/lokasi dari PDF tanpa menyentuh metadata internal. Nama template ≠ judul cetak ≠ nama laporan di proyek.']);
add('10','Tambah atau pilih elemen dan atur propertinya','Properti mengikuti elemen yang dipilih. Batal tidak menerapkan perubahan panel.',`
start|01|Pilih jenis elemen
qtype|11|Jenis yang dipilih?
text|20|Teks tetap / dinamis
shape|21|Bentuk
one|22|Bingkai satu foto
repeat|23|Blok foto berulang
qapply|31|Terapkan perubahan?
apply|41|08 · Draft diperbarui
cancel|42|08 · Draft tetap`, `
start|qtype
qtype|text|Teks|branch
qtype|shape|Bentuk|branch
qtype|one|Satu foto|branch
qtype|repeat|Banyak foto|branch
text|qapply
shape|qapply
one|qapply
repeat|qapply
qapply|apply|Ya
qapply|cancel|Batal|branch`, ['Teks: font, ukuran, bold/italic/underline, warna, rata, spasi; kalau dinamis, pilih kolom sumber (09). Bentuk: isi, garis, sudut, ukuran, posisi, lapisan. Foto tunggal: sumber, crop/utuh, caption dan aturan slot kosong.', 'Blok foto berulang: sumber, kolom, jarak dan caption. Jangan mencampur auto-pagination dengan bingkai absolut. Untuk posisi/ukuran, sediakan alternatif nudge atau nilai numerik selain seret.']);
add('11','Nama, palet, dan ganti preset','Nama dan palet punya panel terpisah. Ganti preset adalah perubahan struktur, bukan sekadar warna.',`
start|01|Atur template
qaction|11|Jenis perubahan?
name|20|Ubah nama galeri
style|21|Ubah palet dokumen
qmodified|22|Draft sudah diedit?
change|31|Terapkan preset baru
qcopy|32|Buat salinan?
copy|42|08 · Edit salinan draft
edit|41|08 · Kembali ke draft`, `
start|qaction
qaction|name|Nama|branch
qaction|style|Palet|branch
qaction|qmodified|Ganti preset|branch
name|edit
style|edit
qmodified|change|Belum
qmodified|qcopy|Sudah|branch
change|edit
qcopy|copy|Ya
qcopy|edit|Batal|branch`, ['Salinan belum tersimpan; simpan identitas baru tetap melewati 13. Draft asal dipertahankan. Balik dari panel tanpa mengonfirmasi perubahan: nama/palet lama tetap.']);
add('12','Coba Isi dan pratinjau','Sandbox menggunakan data contoh, tidak membuat laporan, tidak mengubah foto maupun template tersimpan.',`
start|01|Coba Isi
scenario|11|Pilih contoh data
qrender|21|Hasil bisa dirender?
preview|31|Lihat halaman preview
errorx|32|Lihat penyebab
retry|41|Ubah data contoh
edit|42|08 · Kembali ke draft`, `
start|scenario
scenario|qrender
qrender|preview|Ya
qrender|errorx|Tidak|error
preview|retry|Coba skenario lain
preview|edit|Kembali|branch
errorx|retry|Ubah contoh|return
errorx|edit|Perbaiki desain|branch
retry|scenario|Ulangi|return`, ['Skenario: kosong, nama/caption panjang, kategori hilang dan foto banyak. Kalau kembali, nilai coba isi tidak ikut ke draft. Preview untuk desain, bukan bukti file PDF produk sudah diekspor.']);
add('13','Periksa, simpan, dan pulihkan kegagalan','Tersimpan hanya diumumkan setelah penyimpanan lokal berhasil dan revisi terbaca kembali.',`
start|01|Minta simpan
qcheck|11|Hasil pemeriksaan?
fix|12|08 · Perbaiki bagian
qwarn|22|Lanjut dengan peringatan?
qquota|21|Identitas boleh disimpan?
quota|23|Kuota / kelola template
qstore|31|Hasil simpan lokal?
fail|33|Draft utuh · cek penyebab
saved|41|14 · Template Saya
back|42|08 · Kembali ke draft`, `
start|qcheck
qcheck|fix|Pemblokir|error
qcheck|qwarn|Peringatan|branch
qcheck|qquota|Lolos
qwarn|qquota|Lanjut
qwarn|fix|Perbaiki|branch
qquota|qstore|Ya
qquota|quota|Free penuh|error
quota|qquota|Cek lagi|return
quota|back|Batal|branch
qstore|saved|Berhasil
qstore|fail|Gagal / konflik|error
fail|qcheck|Coba lagi|return
fail|back|Kembali|branch`, ['Pemblokir: kosong, overflow, area footer dilanggar, atau ikatan data invalid. Kontras kosmetik dapat diperlakukan sebagai peringatan jika tetap layak baca. 3/3 berlaku untuk identitas baru; edit identitas yang sama membuat revisi baru. Konflik revisi: muat revisi terbaru atau buat salinan tanpa menimpa; lalu validasi ulang.']);
add('14','Pakai revisi dalam laporan dan ekspor','Laporan selalu berada di proyek dan terikat pada revisi template yang dipilih.',`
start|01|Pilih template tersimpan
qproject|11|Proyek tersedia?
selectx|12|Pilih atau buat proyek
fill|21|Isi laporan dan tambah foto
qready|31|Isi wajib lengkap?
fix|32|Lengkapi data / kategori
qexport|41|Ekspor PDF berhasil?
retry|42|Laporan tetap utuh
end|51|PDF siap dibagikan`, `
start|qproject
qproject|fill|Ya
qproject|selectx|Belum|branch
selectx|fill|Pilih proyek
fill|qready
qready|qexport|Ya
qready|fix|Tidak|error
fix|fill|Perbaiki|return
qexport|end|Ya
qexport|retry|Tidak|error
retry|qexport|Ulangi|return`, ['Simpan laporan sebelum foto kamera dikaitkan. Preview memakai data laporan sebenarnya dan revisi yang dipin. Jika laporan Foto Saja belum memiliki foto atau kategori wajib kosong, jangan ekspor diam-diam. Kategori opsional mengikuti kebijakan template. Jika pengguna membatalkan, kembali ke laporan. Footer sistem selalu ada; foto asli tidak diubah.']);
const handoffs={ '00':['01','07'],'01':['02','03','04','05','06','07'],'02':['08'],'03':['08'],'04':['08'],'05':['08'],'06':['08'],'07':['00','09','10','08'],'08':['09','10','11','12','13'],'09':['08'],'10':['09','08'],'11':['08','13'],'12':['08'],'13':['08','14'],'14':[] };
const byId=new Map(flows.map(f=>[f.id,f]));
const visited=new Set(['00']);
for(const id of visited) for(const next of handoffs[id]){if(!byId.has(next))throw Error(`Invalid handoff ${id} → ${next}`);visited.add(next);}
if(visited.size!==flows.length)throw Error('Unreachable workflows');
const link=id=>`<a href="${id}.html">${id} · ${byId.get(id).title}</a>`;
fs.writeFileSync(`${dir}/index.html`,`<!doctype html><html lang="id"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>FotoLapor · Peta alur Template Studio</title><style>body{margin:0;background:#f5f7f3;color:#142622;font:16px/1.5 system-ui}main{max-width:58rem;padding:2rem 1rem;margin:auto}h1{line-height:1.1;font-size:clamp(2rem,5vw,3.4rem)}a{color:#096044;font-weight:700}li{margin:0 0 .7rem;padding:1rem;border:1px solid #d2e5da;border-radius:12px;background:white}ol{padding:0;list-style:none}p{margin:.35rem 0}small{display:block;margin-top:.5rem}</style><main><p>FOTOLAPOR / TEMPLATE STUDIO</p><h1>Alur keputusan sebelum UI</h1><p>Usulan, bukan implementasi. Mulai di 00, lalu ikuti nomor rute sesuai keputusan di diagram. Kontrol viewer menggunakan bahasa Inggris.</p><p><a href="aturan-transisi.md">Aturan transisi dan data yang dibawa antarlayar</a></p><ol>${flows.map(f=>`<li>${link(f.id)}<p>${f.description}</p>${handoffs[f.id].length?`<small>Terhubung ke: ${handoffs[f.id].map(link).join(' · ')}</small>`:''}</li>`).join('')}</ol></main></html>`);
console.log(flows.length+' connected workflows');
