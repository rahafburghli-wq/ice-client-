#!/usr/bin/env python3
"""Remove GxCore's optional Discord SDK load dependency without shipping the SDK.

The pinned Levi GxCore is a closed AArch64 ELF followed by an embedded ZIP.
This tool redirects its optional social ABI dependency to Ice's existing native
core and adds inert exports for API functions that Ice never calls. It does not
initialize Discord, perform network activity, or provide Discord features.
"""
from __future__ import annotations
import argparse
import hashlib
import io
import re
import struct
import subprocess
import sys
import zipfile
from pathlib import Path

ORIGINAL_GXCORE_GIT_BLOB_SHA1 = "7f838c2c63785862074f6700288322ae76e1806a"
PATCHED_GXCORE_SHA256 = "3ea47cdf2e74c93b1dcef607b6180c84be3cd52ad643a98b8b0e2dfa99971763"
GXCORE_SIZE = 11_003_116
SDK_DEPENDENCY = "libdiscord_partner_sdk.so"
ICE_ABI_PROVIDER = "libice_core.so"
EXPECTED_IMPORT_COUNT = 536
EMBEDDED_LIBRARIES = {
    "lib/libMediaDecoders_Android.so": "408eaa5f1cbb31c48b8c9ed66f08cd48fe2864a69203aac24c32037c5fc4d668",
    "lib/libmaesdk.so": "27a82fe4adb58f0710a14974856ba1d18cb9d101b9d7a92b6d0e9b46d8a2bc6a",
}

class ElfError(RuntimeError):
    pass

def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()

def git_blob_sha1(data: bytes) -> str:
    return hashlib.sha1(b"blob " + str(len(data)).encode("ascii") + b"\0" + data).hexdigest()

def elf_layout(data: bytes):
    if len(data) < 64 or data[:4] != b"\x7fELF" or data[4:6] != b"\x02\x01":
        raise ElfError("Expected ELF64 little-endian input")
    phoff = struct.unpack_from("<Q", data, 32)[0]
    phentsize, phnum = struct.unpack_from("<HH", data, 54)
    shoff = struct.unpack_from("<Q", data, 40)[0]
    shentsize, shnum = struct.unpack_from("<HH", data, 58)
    if phentsize != 56 or shentsize != 64 or shoff == 0 or shnum == 0:
        raise ElfError("Unsupported ELF program/section header layout")
    phdrs = [
        struct.unpack_from("<IIQQQQQQ", data, phoff + i * phentsize)
        for i in range(phnum)
    ]
    shdrs = [
        struct.unpack_from("<IIQQQQIIQQ", data, shoff + i * shentsize)
        for i in range(shnum)
    ]
    return phdrs, shdrs

def dynamic_dependencies(data: bytes):
    phdrs, _ = elf_layout(data)
    loads = [(p[2], p[3], p[5]) for p in phdrs if p[0] == 1]
    dyn = next(((p[2], p[5]) for p in phdrs if p[0] == 2), None)
    if dyn is None or dyn[1] % 16:
        raise ElfError("Missing or malformed PT_DYNAMIC")
    entries = []
    for off in range(dyn[0], dyn[0] + dyn[1], 16):
        tag, value = struct.unpack_from("<qQ", data, off)
        entries.append((tag, value))
        if tag == 0:
            break
    str_vaddr = next((v for t, v in entries if t == 5), None)
    str_size = next((v for t, v in entries if t == 10), None)
    if str_vaddr is None or str_size is None:
        raise ElfError("Dynamic string table metadata is missing")
    str_off = next(
        (po + str_vaddr - pv for po, pv, psz in loads if pv <= str_vaddr < pv + psz),
        None,
    )
    if str_off is None or str_off + str_size > len(data):
        raise ElfError("Dynamic string table lies outside the ELF")
    result = []
    for tag, value in entries:
        if tag != 1:
            continue
        if value >= str_size:
            raise ElfError("DT_NEEDED offset exceeds .dynstr")
        start = str_off + value
        end = data.find(b"\0", start, str_off + str_size)
        if end < 0:
            raise ElfError("Unterminated DT_NEEDED value")
        result.append((data[start:end].decode("ascii"), start, end))
    return result

def symbols(path: Path):
    output = subprocess.check_output(
        ["readelf", "--dyn-syms", "--wide", str(path)],
        text=True,
    )
    result = []
    for line in output.splitlines():
        fields = line.split()
        if len(fields) >= 8 and fields[0].endswith(":"):
            result.append({
                "name": fields[7].split("@")[0],
                "type": fields[3],
                "binding": fields[4],
                "section": fields[6],
            })
    return result

def optional_imports(path: Path):
    imports = [
        s for s in symbols(path)
        if s["section"] == "UND" and s["name"].startswith("Discord_")
    ]
    if any(s["type"] != "FUNC" or s["binding"] != "GLOBAL" for s in imports):
        raise ElfError("Unexpected non-global-function import from the optional SDK ABI")
    names = [s["name"] for s in imports]
    if len(names) != EXPECTED_IMPORT_COUNT or len(set(names)) != EXPECTED_IMPORT_COUNT:
        raise ElfError(f"Expected {EXPECTED_IMPORT_COUNT} unique optional imports, found {len(set(names))}")
    return sorted(names)

def verify_archive(data: bytes):
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            if set(archive.namelist()) != set(EMBEDDED_LIBRARIES):
                raise ElfError("Unexpected embedded ZIP entries in gxcore")
            for name, expected in EMBEDDED_LIBRARIES.items():
                if sha256(archive.read(name)) != expected:
                    raise ElfError(f"Embedded payload changed: {name}")
    except zipfile.BadZipFile as exc:
        raise ElfError(f"Embedded gxcore ZIP is invalid: {exc}") from exc

def generate_assembly(names, output: Path):
    lines = [
        "// Generated by tools/prepare_gxcore_no_discord.py.",
        "// Inert ABI exports for unused optional functions in the closed gxcore binary.",
        "// These functions do not implement or connect to Discord Social SDK.",
        ".section .text",
        ".p2align 2",
    ]
    for name in names:
        lines += [
            f".global {name}",
            f".type {name}, %function",
            f"{name}:",
            "  mov x0, xzr",
            "  mov x1, xzr",
            "  movi v0.2d, #0",
            "  ret",
            f".size {name}, .-{name}",
        ]
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text("\n".join(lines) + "\n", encoding="utf-8")

def prepare(gxcore: Path, assembly: Path):
    original = gxcore.read_bytes()
    if len(original) != GXCORE_SIZE or git_blob_sha1(original) != ORIGINAL_GXCORE_GIT_BLOB_SHA1:
        raise ElfError("Pinned Levi gxcore does not match the reviewed original SHA-1 and size")
    verify_archive(original)
    matches = [x for x in dynamic_dependencies(original) if x[0] == SDK_DEPENDENCY]
    if len(matches) != 1:
        raise ElfError(f"Expected exactly one {SDK_DEPENDENCY} dependency, found {len(matches)}")
    _, start, end = matches[0]
    replacement = ICE_ABI_PROVIDER.encode("ascii")
    if len(replacement) > end - start:
        raise ElfError("Replacement dependency name is too long for safe in-place patching")
    patched = bytearray(original)
    patched[start:end + 1] = replacement + b"\0" * (end - start - len(replacement) + 1)
    patched = bytes(patched)
    if sha256(patched) != PATCHED_GXCORE_SHA256:
        raise ElfError("Patched gxcore hash differs from the reviewed expected output")
    deps = [x[0] for x in dynamic_dependencies(patched)]
    if SDK_DEPENDENCY in deps or deps.count(ICE_ABI_PROVIDER) != 1:
        raise ElfError(f"Unexpected patched DT_NEEDED list: {deps}")
    verify_archive(patched)
    imports = optional_imports(gxcore)
    gxcore.write_bytes(patched)
    generate_assembly(imports, assembly)
    print(f"Removed native load dependency: {SDK_DEPENDENCY} -> {ICE_ABI_PROVIDER}")
    print(f"Patched gxcore SHA-256: {sha256(patched)}")
    print(f"Generated {len(imports)} optional ARM64 ABI exports for Ice core")
    print("Verified embedded libmaesdk.so and media-decoder files are unchanged")

def verify(gxcore: Path, core: Path):
    core_data, provider_data = gxcore.read_bytes(), core.read_bytes()
    if len(core_data) != GXCORE_SIZE or sha256(core_data) != PATCHED_GXCORE_SHA256:
        raise ElfError("Packaged gxcore does not match the reviewed patched binary")
    verify_archive(core_data)
    deps = [x[0] for x in dynamic_dependencies(core_data)]
    if SDK_DEPENDENCY in deps or deps.count(ICE_ABI_PROVIDER) != 1:
        raise ElfError(f"Packaged gxcore still has an unexpected dependency: {deps}")

    provider_deps = [x[0] for x in dynamic_dependencies(provider_data)]
    if SDK_DEPENDENCY in provider_deps or ICE_ABI_PROVIDER in provider_deps:
        raise ElfError(f"Ice native core has an unexpected social/self dependency: {provider_deps}")
    if "AArch64" not in subprocess.check_output(["readelf", "-h", str(core)], text=True):
        raise ElfError("Ice native core is not an AArch64 ELF")

    expected = set(optional_imports(gxcore))
    provider_symbols = symbols(core)
    exported = {
        s["name"] for s in provider_symbols
        if s["section"] != "UND" and s["binding"] == "GLOBAL"
        and s["type"] == "FUNC" and s["name"].startswith("Discord_")
    }
    if exported != expected:
        raise ElfError(
            f"ABI export mismatch in Ice native core: missing={sorted(expected-exported)[:8]}, "
            f"extra={sorted(exported-expected)[:8]}"
        )
    unresolved_social = [
        s["name"] for s in provider_symbols
        if s["section"] == "UND" and s["name"].startswith("Discord_")
    ]
    if unresolved_social:
        raise ElfError(f"Ice native core has unresolved social ABI imports: {unresolved_social[:8]}")
    print(f"Verified gxcore depends on {ICE_ABI_PROVIDER}, not {SDK_DEPENDENCY}")
    print(f"Verified Ice native core provides all {len(expected)} optional social ABI imports")
    print("Verified the embedded gxcore ZIP remains intact; no Discord SDK binary is required")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("prepare", "verify"))
    parser.add_argument("--gxcore", type=Path, required=True)
    parser.add_argument("--assembly-output", type=Path)
    parser.add_argument("--core", type=Path)
    args = parser.parse_args()
    try:
        if args.mode == "prepare":
            if args.assembly_output is None:
                parser.error("prepare requires --assembly-output")
            prepare(args.gxcore, args.assembly_output)
        else:
            if args.core is None:
                parser.error("verify requires --core")
            verify(args.gxcore, args.core)
    except (OSError, ValueError, ElfError, struct.error, subprocess.CalledProcessError) as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
