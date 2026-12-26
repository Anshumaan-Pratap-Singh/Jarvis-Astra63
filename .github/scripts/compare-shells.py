"""Shows that the two Windows programs around the PC app are the ones that Java's own packager brings, with nothing added.

Neither is signed: jpackage puts the app's name and icon into them, which changes the file. Their code must still be the same as in
the JDK, byte for byte. Only the resources (.rsrc) may differ, and the installer proper lies in there too.

Usage: compare-shells.py <JDK 25> <Jarvis.exe> <installer>
"""
import glob
import hashlib
import struct
import subprocess
import sys
import tempfile


def sections(path):
    data = open(path, "rb").read()
    start = struct.unpack_from("<I", data, 0x3C)[0]
    assert data[start:start + 4] == b"PE\0\0", path
    count, optional = struct.unpack_from("<H", data, start + 6)[0], struct.unpack_from("<H", data, start + 20)[0]
    found, end = {}, 0
    for i in range(count):
        at = start + 24 + optional + 40 * i
        name = data[at:at + 8].rstrip(b"\0").decode()
        size, where = struct.unpack_from("<II", data, at + 16)
        found[name] = hashlib.sha256(data[where:where + size]).hexdigest()
        end = max(end, where + size)
    return found, len(data) - end


jdk, app, installer = sys.argv[1:]
with tempfile.TemporaryDirectory() as folder:
    subprocess.run([jdk + "/bin/jimage", "extract", "--dir", folder, "--include", "regex:/jdk.jpackage/.*\\.exe", jdk + "/lib/modules"], check=True)
    originals = {path: sections(path)[0] for path in glob.glob(folder + "/**/*.exe", recursive=True)}
print("In the JDK:", ", ".join(path.replace("\\", "/").split("/")[-1] for path in originals))
failed = False
for path in app, installer:
    mine, extra = sections(path)
    code = {name: sum for name, sum in mine.items() if name not in (".rsrc", ".reloc")}
    twins = [name for name, theirs in originals.items() if all(theirs.get(section) == sum for section, sum in code.items())]
    print(path, "| same as", [t.replace("\\", "/").split("/")[-1] for t in twins] or "NOTHING", "in", " ".join(code), "| bytes after the end:", extra)
    if not twins or extra:
        failed = True
        for name, theirs in originals.items():
            print("  ", name, {section: theirs.get(section) == sum for section, sum in mine.items()})
sys.exit(failed)
