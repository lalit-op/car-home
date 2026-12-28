"""Is a signed app an exact copy of the unsigned one? python3 same-app.py signed.apk unsigned.apk

Compares every file inside, in order and still packed, byte for byte. Only the signature itself may be extra:
Android 5 and 6 need it as three files in META-INF, newer versions as a block between the files.
"""
import re
import struct
import sys
import zipfile

SIGNATURE = re.compile(r"META-INF/(MANIFEST\.MF|[^/]+\.(SF|RSA|DSA|EC))")


def parts(path):
    data = open(path, "rb").read()
    out = []
    for i in zipfile.ZipFile(path).infolist():
        name, extra = struct.unpack("<HH", data[i.header_offset + 26:i.header_offset + 30])
        start = i.header_offset + 30 + name + extra
        out.append((i.filename, i.compress_type, i.file_size, i.CRC, data[start:start + i.compress_size]))
    return out


signed, unsigned = parts(sys.argv[1]), parts(sys.argv[2])
if len({p[0] for p in signed}) != len(signed) or [p for p in signed if not SIGNATURE.fullmatch(p[0])] != unsigned:
    sys.exit("DIFFERENT: the signed app is not a copy of this one")
print("Exact copy")
