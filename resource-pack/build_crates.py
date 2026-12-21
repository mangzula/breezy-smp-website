import json, zipfile, struct, zlib, random
from pathlib import Path
out=Path("Breezy-Crates.zip")
def png(palette,seed):
    r=random.Random(seed)
    w=h=32
    raw=bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            c=palette[0]
            if x in (0,31) or y in (0,31): c=palette[1]
            elif x in (2,29) or y in (2,29): c=palette[2]
            elif r.random()<0.13: c=palette[1]
            if 12<=x<=19 and 12<=y<=19 and abs(x-15.5)+abs(y-15.5)<5: c=palette[3]
            raw.extend(c)
    def chunk(t,d): return struct.pack(">I",len(d))+t+d+struct.pack(">I",zlib.crc32(t+d)&0xffffffff)
    return b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">2I5B",w,h,8,2,0,0,0))+chunk(b"IDAT",zlib.compress(raw))+chunk(b"IEND",b"")
pal={"combat":[(38,39,46),(65,66,74),(182,38,48),(255,106,78)],"elite":[(49,27,73),(82,49,112),(218,161,50),(255,224,133)],"breeze":[(25,61,87),(44,98,130),(62,191,219),(174,245,255)]}
def dump(x): return json.dumps(x,separators=(",",":"))
with zipfile.ZipFile(out,"w",zipfile.ZIP_DEFLATED) as z:
    z.writestr("pack.mcmeta",dump({"pack":{"description":"Breezy SMP Crates","min_format":[75,0],"max_format":[75,0]}}))
    # Explicitly register the custom sprites in the block atlas used by item displays.
    z.writestr("assets/minecraft/atlases/blocks.json",dump({"sources":[{"type":"minecraft:single","resource":f"breezy:block/{name}_panel"} for name in pal]}))
    for i,(name,colors) in enumerate(pal.items()):
        z.writestr(f"assets/breezy/textures/block/{name}_panel.png",png(colors,i))
        els=[]
        def cube(a,b,t):
            els.append({"from":a,"to":b,"faces":{d:{"texture":"#"+t} for d in ("north","south","east","west","up","down")}})
        cube([1,1,1],[15,14,15],"panel")
        cube([0,0,0],[16,2,16],"trim")
        cube([0,10,0],[16,13,16],"trim")
        cube([1,13,1],[15,15,15],"panel")
        for x in (0,13):
            for y in (0,13): cube([x,2,y],[x+3,10,y+3],"trim")
        for x in (3,11):
            cube([x,2,0],[x+2,13,1],"accent")
            cube([x,2,15],[x+2,13,16],"accent")
            cube([x,14,1],[x+2,15,15],"accent")
        cube([6,7,0],[10,11,1],"accent")
        model={"parent":"minecraft:block/block","textures":{"panel":f"breezy:block/{name}_panel","trim":f"breezy:block/{name}_panel","accent":f"breezy:block/{name}_panel","particle":f"breezy:block/{name}_panel"},"elements":els}
        z.writestr(f"assets/breezy/models/block/{name}_crate.json",dump(model))
        z.writestr(f"assets/breezy/items/{name}_crate.json",dump({"model":{"type":"minecraft:model","model":f"breezy:block/{name}_crate"}}))
print(out)
