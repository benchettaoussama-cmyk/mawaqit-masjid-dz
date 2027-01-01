#!/usr/bin/env python3
"""يبني نسخة الويب (الآيفون) في مجلد site من web/ ومن بيانات تطبيق أندرويد نفسها، حتى لا تختلف النسختان."""
import hashlib, json, pathlib, re, shutil

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / 'app/src/main/java/dz/mawaqit/masjid'
RES = ROOT / 'app/src/main/res'
OUT = ROOT / 'site'


def read(name):
    return (SRC / name).read_text('utf-8')


def text(s):
    return json.loads('"' + s + '"')


def wilayas():
    return [[int(i), n, float(a), float(o)] for i, n, a, o in
            re.findall(r'Wilaya\((\d+), "([^"]+)", ([-\d.]+), ([-\d.]+)\)', read('Wilayas.kt'))]


def duas():
    after, every = read('Duas.kt').split('val all = listOf(')
    get = lambda s: [[text(a), text(b)] for a, b in re.findall(r'Dua\("((?:[^"\\]|\\.)*)", "([^"]*)"\)', s)]
    return get(after), get(every)


def palettes():
    """label ثم ثمانية ألوان ثم light اختياري."""
    out = []
    for m in re.finditer(r'^    ([A-Z]+)\("([^"]+)", (.*?)\)[,;]', read('Themes.kt'), re.M):
        colors = re.findall(r'0xFF(\w{6})', m[3])
        if len(colors) == 8:
            out.append([m[1], m[2], ['#' + c for c in colors], m[3].endswith('true')])
    return out


def patterns():
    block = read('Themes.kt').split('enum class Pattern')[1]
    return re.findall(r'^    ([A-Z]+)\("([^"]+)"\)', block, re.M)


def voices():
    s = read('AdhanAudio.kt')
    source = re.search(r'SOURCE = "([^"]+)"', s)[1]
    audio = {n: [(source if pre else '') + u, sha] for n, pre, u, sha in
             re.findall(r'^    ([A-Z_]+)\(\s*(SOURCE \+ )?"([^"]+)",\s*"(\w{64})"', s, re.M)}
    return [[label, audio[a], audio[f], note] for label, a, f, note in
            re.findall(r'^    [A-Z_]+\("([^"]+)", AdhanAudio\.(\w+), AdhanAudio\.(\w+), "([^"]+)"\)', s, re.M)]


def photos():
    return [[f, text(p), text(c), float(x or .5)] for f, p, c, x in
            re.findall(r'Photo\(R\.drawable\.(\w+), "([^"]+)", "([^"]+)"(?:, ([\d.]+)f)?\)', read('AdhanPhotos.kt'))]


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    OUT.mkdir()
    for f in ('index.html', 'style.css', 'ornaments.js', 'app.js', 'manifest.webmanifest', 'icon-180.png', 'icon-512.png'):
        shutil.copy(ROOT / 'web' / f, OUT)
    for f in ('cairo_bold', 'reem_kufi', 'amiri_bold'):
        shutil.copy(RES / f'font/{f}.ttf', OUT)
    shutil.copy(RES / 'raw/mosques.txt', OUT)
    pics = photos()
    for p in pics:
        shutil.copy(RES / f'drawable-nodpi/{p[0]}.webp', OUT)
    after, every = duas()
    version = re.search(r'versionName = "(.*?)"', (ROOT / 'app/build.gradle.kts').read_text())[1]
    data = dict(version=version, wilayas=wilayas(), afterPrayer=after, duas=every, palettes=palettes(),
                patterns=patterns(), voices=voices(), photos=pics)
    assert len(data['wilayas']) == 69 and len(after) == 5 and len(every) == 21, 'بيانات ناقصة'
    assert len(data['palettes']) == 12 and len(data['patterns']) == 10 and len(data['voices']) == 13, 'بيانات ناقصة'
    (OUT / 'data.js').write_text('const DATA = ' + json.dumps(data, ensure_ascii=False) + ';\n', 'utf-8')
    files = sorted(p.name for p in OUT.iterdir())
    digest = hashlib.sha256(b''.join((OUT / f).read_bytes() for f in files)).hexdigest()[:12]
    sw = (ROOT / 'web/sw.js').read_text('utf-8')
    (OUT / 'sw.js').write_text(sw.replace('__VERSION__', digest).replace('__FILES__', json.dumps(['./'] + files)), 'utf-8')
    print(f'{len(files)} ملفًا، الإصدار {version}، {len(pics)} صورة')


main()
