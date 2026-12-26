"""Google Play: every 64-bit native library must be aligned to 16 KB."""
import struct, sys, zipfile

bad = 0
with zipfile.ZipFile(sys.argv[1]) as z:
    for name in z.namelist():
        if not name.endswith(".so"): continue
        b = z.read(name)
        if b[4] != 2: continue  # 32-bit
        off = struct.unpack_from("<Q", b, 32)[0]
        size, count = struct.unpack_from("<HH", b, 54)
        align = min(struct.unpack_from("<Q", b, off + i * size + 48)[0] for i in range(count) if struct.unpack_from("<I", b, off + i * size)[0] == 1)
        ok = align >= 16384
        bad += not ok
        print("OK " if ok else "BAD", name, hex(align))
if bad: sys.exit("::error::native library not aligned to 16 KB")
