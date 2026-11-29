#!/usr/bin/env python3
"""
Writes a valid but EMPTY shared library (about 400 bytes) named libsherpa-onnx-jni.so for arm64-v8a and x86_64.

Why it exists: the sherpa-onnx Kotlin classes call System.loadLibrary("sherpa-onnx-jni") the first time they are used, and that call only
looks inside the app's own library folder. The real 25 MB library is NOT in the APK any more (it is downloaded when the user switches on
"Clearer listening" and loaded with System.load from the app's private folder), so this empty library is what makes that loadLibrary call
succeed. Android finds the JNI functions in whichever library of the app has them, so the real one, loaded by path, is used.

Run:  python app/tools/make_stub_so.py      (rewrites app/src/main/jniLibs/<abi>/libsherpa-onnx-jni.so)
No compiler needed. Layout: ELF header, 3 program headers (LOAD, DYNAMIC, GNU_STACK), 1 null symbol, a 1-bucket hash, strings, dynamic table.
"""
import os
import struct

SONAME = b"libsherpa-onnx-jni.so"
ABIS = {"arm64-v8a": 183, "x86_64": 62}        # ELF machine numbers (EM_AARCH64, EM_X86_64)


def build(machine: int) -> bytes:
    ehdr_size, phdr_size, phnum = 64, 56, 3
    symtab = ehdr_size + phdr_size * phnum          # 232
    symtab_size = 24                                # only the mandatory null symbol
    hashtab = symtab + symtab_size                  # 256
    hash_size = 16                                  # nbucket=1, nchain=1, bucket[0]=0, chain[0]=0
    strtab = hashtab + hash_size                    # 272
    strs = b"\0" + SONAME + b"\0"
    dynamic = (strtab + len(strs) + 7) & ~7
    dyn = [(14, 1), (4, hashtab), (5, strtab), (6, symtab), (10, len(strs)), (11, 24), (0, 0)]   # SONAME HASH STRTAB SYMTAB STRSZ SYMENT NULL
    dyn_size = 16 * len(dyn)
    # Android's linker also wants a section header table with a valid section-name string table ("invalid e_shstrndx" otherwise)
    shstr = b"\0.shstrtab\0.dynamic\0.dynstr\0"
    shstr_off = dynamic + dyn_size
    sh_off = (shstr_off + len(shstr) + 7) & ~7
    shnum = 4                                       # null, .shstrtab, .dynamic, .dynstr
    total = sh_off + 64 * shnum

    out = bytearray()
    out += b"\x7fELF" + bytes([2, 1, 1, 0]) + bytes(8)                       # 64-bit, little endian, version 1
    out += struct.pack("<HHIQQQIHHHHHH", 3, machine, 1, 0, ehdr_size, sh_off, 0, ehdr_size, phdr_size, phnum, 64, shnum, 1)
    out += struct.pack("<IIQQQQQQ", 1, 6, 0, 0, 0, total, total, 0x4000)       # PT_LOAD, RW, whole file, 16 KB aligned
    out += struct.pack("<IIQQQQQQ", 2, 6, dynamic, dynamic, dynamic, dyn_size, dyn_size, 8)   # PT_DYNAMIC
    out += struct.pack("<IIQQQQQQ", 0x6474E551, 6, 0, 0, 0, 0, 0, 16)           # PT_GNU_STACK (not executable)
    assert len(out) == symtab
    out += bytes(symtab_size)
    out += struct.pack("<IIII", 1, 1, 0, 0)
    out += strs
    out += bytes(dynamic - len(out))
    for tag, val in dyn:
        out += struct.pack("<qQ", tag, val)
    out += shstr
    out += bytes(sh_off - len(out))
    sh = "<IIQQQQIIQQ"
    out += struct.pack(sh, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)                                          # null section
    out += struct.pack(sh, 1, 3, 0, 0, shstr_off, len(shstr), 0, 0, 1, 0)                          # .shstrtab (SHT_STRTAB)
    out += struct.pack(sh, 11, 6, 3, dynamic, dynamic, dyn_size, 3, 0, 8, 16)                       # .dynamic (SHT_DYNAMIC, WA), its strings are section 3
    out += struct.pack(sh, 20, 3, 2, strtab, strtab, len(strs), 0, 0, 1, 0)                        # .dynstr (SHT_STRTAB, A)
    assert len(out) == total
    return bytes(out)


if __name__ == "__main__":
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "jniLibs")
    for abi, machine in ABIS.items():
        d = os.path.join(root, abi)
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "libsherpa-onnx-jni.so"), "wb") as f:
            f.write(build(machine))
        print("wrote", abi)
