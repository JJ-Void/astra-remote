#!/usr/bin/env python3
"""Writes a PyInstaller version-info resource (file metadata shown in Explorer/AV)."""
import sys

ver = sys.argv[1] if len(sys.argv) > 1 else "1.0.0"
out = sys.argv[2] if len(sys.argv) > 2 else "version_info.txt"
parts = (ver.split(".") + ["0", "0", "0", "0"])[:4]
t = tuple(int(p) for p in parts)
open(out, "w", encoding="utf-8").write(f"""VSVersionInfo(
  ffi=FixedFileInfo(filevers={t}, prodvers={t}, mask=0x3f, flags=0x0, OS=0x40004,
                    fileType=0x1, subtype=0x0, date=(0, 0)),
  kids=[
    StringFileInfo([StringTable('041904B0', [
      StringStruct('CompanyName', 'Astra Smart Systems'),
      StringStruct('FileDescription', 'Astra Remote - phone touchpad and remote for PC'),
      StringStruct('FileVersion', '{ver}'),
      StringStruct('InternalName', 'AstraRemote'),
      StringStruct('LegalCopyright', 'Astra Smart Systems'),
      StringStruct('OriginalFilename', 'AstraRemote.exe'),
      StringStruct('ProductName', 'Astra Remote'),
      StringStruct('ProductVersion', '{ver}')])]),
    VarFileInfo([VarStruct('Translation', [1049, 1200])])
  ]
)
""")
print("wrote", out, ver)
