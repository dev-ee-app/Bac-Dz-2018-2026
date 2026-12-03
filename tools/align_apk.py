#!/usr/bin/env python3
"""مصفّي APK: يضمن محاذاة الموارد المضغوطة بشكل STORED (resources.arsc)
حسب متطلبات أندرويد 11+ (targetSdk 30+)، بديل عن أداة zipalign غير المتوفرة في Termux.
الاستخدام: python3 align_apk.py in.apk out.apk
"""
import struct
import sys
import zlib

LOCAL_SIG = b"PK\x03\x04"
CENTRAL_SIG = b"PK\x01\x02"
EOCD_SIG = b"PK\x05\x06"


def parse_zip(data: bytes):
    """قراءة جميع المدخلات من ملف ZIP."""
    # البحث عن EOCD من النهاية
    eocd_pos = data.rfind(EOCD_SIG)
    if eocd_pos < 0:
        raise ValueError("EOCD not found")
    entries_count = struct.unpack_from("<H", data, eocd_pos + 10)[0]
    cd_offset = struct.unpack_from("<I", data, eocd_pos + 16)[0]

    entries = []
    pos = cd_offset
    for _ in range(entries_count):
        if data[pos:pos + 4] != CENTRAL_SIG:
            raise ValueError("bad central directory")
        method = struct.unpack_from("<H", data, pos + 10)[0]
        crc = struct.unpack_from("<I", data, pos + 16)[0]
        csize = struct.unpack_from("<I", data, pos + 20)[0]
        usize = struct.unpack_from("<I", data, pos + 24)[0]
        name_len = struct.unpack_from("<H", data, pos + 28)[0]
        extra_len = struct.unpack_from("<H", data, pos + 30)[0]
        comment_len = struct.unpack_from("<H", data, pos + 32)[0]
        lho = struct.unpack_from("<I", data, pos + 42)[0]
        name = data[pos + 46:pos + 46 + name_len].decode("utf-8")
        pos += 46 + name_len + extra_len + comment_len

        # قراءة الترويسة المحلية للمدخل
        if data[lho: lho + 4] != LOCAL_SIG:
            raise ValueError("bad local header for %s" % name)
        l_name_len = struct.unpack_from("<H", data, lho + 26)[0]
        l_extra_len = struct.unpack_from("<H", data, lho + 28)[0]
        data_start = lho + 30 + l_name_len + l_extra_len
        raw = data[data_start: data_start + csize]

        entries.append({"name": name, "method": method, "crc": crc,
                        "csize": csize, "usize": usize, "raw": raw})
    return entries


def align_apk(src: str, dst: str):
    with open(src, "rb") as f:
        data = f.read()
    entries = parse_zip(data)

    out = bytearray()
    central = bytearray()
    for e in entries:
        name = e["name"].encode("utf-8")
        raw = e["raw"]
        method = e["method"]

        # resources.arsc يجب أن يكون STORED (غير مضغوط) ومحاذاة 4 بايت
        if name == b"resources.arsc":
            if method != 0:
                raw = zlib.decompress(raw, -15)
                method = 0
                e["crc"] = zlib.crc32(raw) & 0xFFFFFFFF
                e["usize"] = len(raw)

        base = len(out) + 30 + len(name)
        pad_total = 0
        if method == 0:
            need = (4 - (base % 4)) % 4
            if need:
                # حقل Extra صالح: id=0x0000 + size + بيانات
                if need < 4:
                    pad_total = 4 + need
                else:
                    pad_total = need
        else:
            # الملفات المضغوطة نحاذيها كذلك لمزيد من التوافق
            need = (4 - (base % 4)) % 4
            if need:
                pad_total = 4 + need if need < 4 else need

        extra = b""
        if pad_total >= 4:
            size_field = pad_total - 4
            extra = struct.pack("<HH", 0, size_field) + b"\x00" * size_field

        data_start = base + len(extra)

        lho = len(out)
        out += LOCAL_SIG
        out += struct.pack("<HHH", 20, 0, method)
        out += struct.pack("<HH", 0, 0)          # وقت + تاريخ التعديل
        out += struct.pack("<I", e["crc"])
        out += struct.pack("<I", len(raw))
        out += struct.pack("<I", e["usize"])
        out += struct.pack("<HH", len(name), len(extra))
        out += name
        out += extra
        assert data_start == len(out), (data_start, len(out))
        out += raw

        # سجل الدليل المركزي (46 بايت للمدخل)
        central += CENTRAL_SIG
        central += struct.pack("<HHHHHH", 20, 20, 0, method, 0, 0)
        central += struct.pack("<I", e["crc"])
        central += struct.pack("<I", len(raw))
        central += struct.pack("<I", e["usize"])
        central += struct.pack("<HHHHH", len(name), 0, 0, 0, 0)
        central += struct.pack("<I", 0)  # السمات الخارجية
        central += struct.pack("<I", lho)
        central += name

    cd_offset = len(out)
    out += central
    out += EOCD_SIG
    out += struct.pack("<HHHHIIH", 0, 0, len(entries), len(entries), len(central), cd_offset, 0)

    with open(dst, "wb") as f:
        f.write(bytes(out))
    print("aligned APK: %d entries -> %s" % (len(entries), dst))


if __name__ == "__main__":
    align_apk(sys.argv[1], sys.argv[2])
