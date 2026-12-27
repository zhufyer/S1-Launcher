import struct
BLOCK={10:8,26:8,12:16,27:16,24:16,25:16, 34:8, 47:16, 45:8, 46:8}  # DXT1,BC4,DXT5,BC5,BC6H,BC7,ETC_RGB4,ETC2_RGBA8,ETC2_RGB,ETC2_RGBA1
BPP={1:1,2:2,3:3,4:4,5:4,7:2,9:2,13:2,14:4,15:2,16:4,17:8,18:4,19:8,20:16,62:2,63:1}
def mip_size(fmt,w,h):
    w=max(1,w);h=max(1,h)
    if fmt in BLOCK: return ((w+3)//4)*((h+3)//4)*BLOCK[fmt]
    if fmt in BPP: return w*h*BPP[fmt]
    return None
class R:
    def __init__(s,b): s.b=b; s.p=0
    def align(s): s.p=(s.p+3)&~3
    def i32(s): v=struct.unpack_from('<i',s.b,s.p)[0]; s.p+=4; return v
    def u32(s): v=struct.unpack_from('<I',s.b,s.p)[0]; s.p+=4; return v
    def u64(s): v=struct.unpack_from('<Q',s.b,s.p)[0]; s.p+=8; return v
    def f32(s): v=struct.unpack_from('<f',s.b,s.p)[0]; s.p+=4; return v
    def bool(s): v=s.b[s.p]; s.p+=1; return v
    def str(s): n=s.i32(); v=bytes(s.b[s.p:s.p+n]); s.p+=n; s.align(); return v
    def bytes_(s): n=s.i32(); v=bytes(s.b[s.p:s.p+n]); s.p+=n; s.align(); return v
def parse(b):
    r=R(b); t={}
    t['name']=r.str(); t['ffmt']=r.i32(); t['b1']=r.bool(); t['b2']=r.bool(); r.align()
    t['w']=r.i32(); t['h']=r.i32(); t['size']=r.i32(); t['stripped']=r.i32(); t['fmt']=r.i32(); t['mips']=r.i32()
    t['readable']=r.bool(); t['pre']=r.bool(); t['ignlim']=r.bool(); r.align()
    t['group']=r.str(); t['stream']=r.bool(); r.align()
    t['prio']=r.i32(); t['images']=r.i32(); t['dim']=r.i32()
    t['settings']=bytes(b[r.p:r.p+24]); r.p+=24
    t['lmfmt']=r.i32(); t['cs']=r.i32(); t['blob']=r.bytes_()
    t['data']=r.bytes_()
    t['off']=r.u64(); t['ssize']=r.u32(); t['path']=r.str()
    t['end']=r.p; return t
def build(t):
    o=bytearray()
    def al():
        while len(o)%4: o.append(0)
    def s_(v): o.extend(struct.pack('<i',len(v))); o.extend(v); al()
    s_(t['name']); o.extend(struct.pack('<i',t['ffmt'])); o.extend(bytes([t['b1'],t['b2']])); al()
    o.extend(struct.pack('<6i',t['w'],t['h'],t['size'],t['stripped'],t['fmt'],t['mips']))
    o.extend(bytes([t['readable'],t['pre'],t['ignlim']])); al()
    s_(t['group']); o.append(t['stream']); al()
    o.extend(struct.pack('<3i',t['prio'],t['images'],t['dim'])); o.extend(t['settings'])
    o.extend(struct.pack('<2i',t['lmfmt'],t['cs'])); s_(t['blob']); s_(t['data'])
    o.extend(struct.pack('<QI',t['off'],t['ssize'])); s_(t['path'])
    return bytes(o)
