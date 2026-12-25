"""Optional developer tool. Pass paths to Noto Sans SC VF and Inter VF.
Requires fonttools. Keep both OFL files in res/raw/. Prebuilt subsets are included.
"""
from pathlib import Path
import sys
import re
from fontTools.ttLib import TTFont
from fontTools.subset import Options, Subsetter
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.recordingPen import DecomposingRecordingPen

main = Path(__file__).resolve().parents[1] / 'app/src/main'
target = main / 'res/font'
target.mkdir(parents=True, exist_ok=True)
noto, inter = sys.argv[1:]
body = ''.join(p.read_text(encoding='utf8') for p in (main/'java').rglob('*.java'))
chars = set(''.join(re.findall(r'"([^"\n]*)"', body)))
chars = {x for x in chars if x.isprintable()} | set('0123456789:+./- ·')
numbers = '0123456789:'
notice = '\n'.join((main / 'res/raw' / (family+'_license.txt')).read_text(encoding='utf8').splitlines()[0] for family in ['noto','inter'])

def prepare(file, text, weight, optical, features=()):
    font = TTFont(file, recalcTimestamp=False)
    options = Options()
    options.hinting = False
    options.layout_features = list(features)
    options.name_IDs = [0,1,2,3,4,5,6,13,14]
    options.notdef_outline = True
    options.drop_tables += ['vmtx','vhea','VORG','BASE','STAT','DSIG']
    sub = Subsetter(options=options)
    sub.populate(text=''.join(text))
    sub.subset(font)
    coords = {'wght':weight,'opsz':optical}
    axes = {a.axisTag:coords.get(a.axisTag,a.defaultValue) for a in font['fvar'].axes}
    instantiateVariableFont(font,axes,inplace=True)
    for t in ('STAT', 'GDEF', 'GPOS', 'kern'):
        if t in font:
            del font[t]
    return font

def save(font, filename, style, text):
    name = 'Evening UI ' + style
    names = font['name']
    names.names.clear()
    for k,v in {0:notice,1:name,2:'Regular',3:name+' 1.0',4:name,5:'Version 1.0',
                6:name.replace(' ',''),13:'SIL Open Font License, Version 1.1. See the bundled licenses.',
                14:'https://openfontlicense.org/'}.items():
        names.setName(v,k,3,1,1033)
    path = target / (filename+'.ttf')
    font.save(path)
    face = TTFont(path,checkChecksums=2)
    face.ensureDecompiled()
    cmap=face.getBestCmap()
    missing = [c for c in text if ord(c) not in cmap]
    assert not missing, missing
    assert 'fvar' not in face
    assert all(face['glyf'][cmap[ord(c)]].numberOfContours != 0 for c in text if not c.isspace())
    print(filename, len(cmap), path.stat().st_size, 'bytes')

# Bake tabular alternates directly into the map so the timer works on older renderers.
for filename,style,weight,optical in [
        ('timer_digits','Light',265,32),('wheel_digits','Numbers',420,25)]:
    num = prepare(inter,numbers,weight,optical,['tnum'])
    subs = {}
    if 'GSUB' in num:
        gsub = num['GSUB'].table
        for f in gsub.FeatureList.FeatureRecord:
            if f.FeatureTag == 'tnum':
                for n in f.Feature.LookupListIndex:
                    for table in gsub.LookupList.Lookup[n].SubTable:
                        subs.update(table.mapping)
        del num['GSUB']
    for table in num['cmap'].tables:
        if table.isUnicode():
            for c,g in list(table.cmap.items()):
                table.cmap[c] = subs.get(g,g)
    cmap = num.getBestCmap()
    assert len({num['hmtx'][cmap[ord(c)]][0] for c in '0123456789'}) == 1
    save(num,filename,style,numbers)

for filename,style,weight in [('body_text','Text',405),('medium_text','Medium',515),('heading_text','Heading',665)]:
    base = prepare(noto, chars, weight, 16)
    ascii_face = prepare(inter, [c for c in chars if ord(c)<128],weight,16)
    ratio = base['head'].unitsPerEm/ascii_face['head'].unitsPerEm
    gs = ascii_face.getGlyphSet()
    cmap = base.getBestCmap()
    for point, name in ascii_face.getBestCmap().items():
        if point not in cmap or point==32: continue
        glyph = cmap[point]
        pen = DecomposingRecordingPen(gs)
        gs[name].draw(pen)
        dest = TTGlyphPen(None)
        pen.replay(TransformPen(dest, (ratio,0,0,ratio,0,0)))
        base['glyf'][glyph] = dest.glyph()
        base['hmtx'][glyph] = tuple(round(m*ratio) for m in ascii_face['hmtx'][name])
    save(base,filename,style,chars)
